//! Who is signed in, kept in SQLite so that a restart signs nobody out.
//!
//! The browser holds a random cookie, and the database only a hash of it. Jellyfin's token is
//! encrypted. So the database alone is of no use to someone who gets hold of it.

use std::{
    fs,
    io::{ErrorKind, Write},
    path::Path,
    sync::{Mutex, MutexGuard, PoisonError},
    time::{SystemTime, UNIX_EPOCH},
};

use aws_lc_rs::{
    aead::{AES_256_GCM, Aad, LessSafeKey, NONCE_LEN, Nonce, UnboundKey},
    digest, rand,
};
use rusqlite::{Connection, OptionalExtension, params};

const DAY: i64 = 24 * 60 * 60;
/// Someone who hasn't opened Harmonious for this long is signed out.
pub const KEEP_SECONDS: i64 = 90 * DAY;

/// One browser, signed in to one Jellyfin account.
#[derive(Clone)]
pub struct Session {
    pub server_url: String,
    pub server_name: String,
    /// Jellyfin's own ID, which stays the same when its address changes.
    pub server_id: String,
    pub user_id: String,
    pub user_name: String,
    pub device_id: String,
    pub device_name: String,
    pub token: String,
}

pub struct Store {
    database: Mutex<Connection>,
    key: LessSafeKey,
    /// JELLYFIN_URL. Sessions made with another value don't count, so that a token is never sent to
    /// a server it wasn't made for.
    fixed: String,
}

impl Store {
    pub fn open(data: &Path, secret: Option<&str>, fixed: Option<&str>) -> Result<Self, String> {
        let refused = |e: &dyn std::fmt::Display| {
            format!(
                "Can't write to the data folder {}: {e}. If it is a folder of this machine, it has to \
                 belong to the user Harmonious runs as, which is 65532 in Docker.",
                data.display()
            )
        };
        fs::create_dir_all(data).map_err(|e| refused(&e))?;
        let key = key(data, secret).map_err(|e| refused(&e))?;
        let database = Connection::open(data.join("harmonious.db")).map_err(|e| refused(&e))?;
        database
            .execute_batch(
                "CREATE TABLE IF NOT EXISTS sessions (
                    id BLOB PRIMARY KEY,
                    fixed TEXT NOT NULL,
                    server_url TEXT NOT NULL,
                    server_name TEXT NOT NULL,
                    server_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    user_name TEXT NOT NULL,
                    device_id TEXT NOT NULL,
                    device_name TEXT NOT NULL,
                    token BLOB NOT NULL,
                    seen INTEGER NOT NULL
                ) STRICT",
            )
            .map_err(|e| refused(&e))?;
        database
            .execute("DELETE FROM sessions WHERE seen < ?1", [now() - KEEP_SECONDS])
            .map_err(|e| refused(&e))?;
        let key = UnboundKey::new(&AES_256_GCM, &key).expect("the key is 32 bytes");
        Ok(Self {
            database: Mutex::new(database),
            key: LessSafeKey::new(key),
            fixed: fixed.unwrap_or_default().to_owned(),
        })
    }

    /// Keeps a session and returns the cookie that finds it again.
    pub fn add(&self, session: &Session) -> rusqlite::Result<String> {
        let cookie = random_id();
        let id = hash(&cookie);
        self.database().execute(
            "INSERT INTO sessions (id, fixed, server_url, server_name, server_id, user_id, user_name,
                device_id, device_name, token, seen)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)",
            params![
                id,
                self.fixed,
                session.server_url,
                session.server_name,
                session.server_id,
                session.user_id,
                session.user_name,
                session.device_id,
                session.device_name,
                self.encrypt(&id, &session.token),
                now(),
            ],
        )?;
        Ok(cookie)
    }

    /// None if there is no such session, it is too old, or it was encrypted with another key.
    pub fn find(&self, cookie: &str) -> rusqlite::Result<Option<Session>> {
        let id = hash(cookie);
        let found = self
            .database()
            .query_row(
                "SELECT server_url, server_name, server_id, user_id, user_name, device_id, device_name, token
                 FROM sessions WHERE id = ?1 AND fixed = ?2 AND seen >= ?3",
                params![id, self.fixed, now() - KEEP_SECONDS],
                |row| {
                    let session = Session {
                        server_url: row.get(0)?,
                        server_name: row.get(1)?,
                        server_id: row.get(2)?,
                        user_id: row.get(3)?,
                        user_name: row.get(4)?,
                        device_id: row.get(5)?,
                        device_name: row.get(6)?,
                        token: String::new(),
                    };
                    Ok((session, row.get::<_, Vec<u8>>(7)?))
                },
            )
            .optional()?;
        Ok(found.and_then(|(session, token)| Some(Session { token: self.decrypt(&id, &token)?, ..session })))
    }

    /// Starts the time until a session is too old again.
    pub fn touch(&self, cookie: &str) -> rusqlite::Result<()> {
        self.database()
            .execute("UPDATE sessions SET seen = ?1 WHERE id = ?2", params![now(), hash(cookie)])?;
        Ok(())
    }

    pub fn remove(&self, cookie: &str) -> rusqlite::Result<()> {
        self.database().execute("DELETE FROM sessions WHERE id = ?1", [hash(cookie)])?;
        Ok(())
    }

    fn database(&self) -> MutexGuard<'_, Connection> {
        self.database.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// `id` is tied in, so that a token can't be moved to another session's row.
    fn encrypt(&self, id: &[u8], text: &str) -> Vec<u8> {
        let mut nonce = [0; NONCE_LEN];
        rand::fill(&mut nonce).expect("the system gives random numbers");
        let mut sealed = text.as_bytes().to_vec();
        self.key
            .seal_in_place_append_tag(Nonce::assume_unique_for_key(nonce), Aad::from(id), &mut sealed)
            .expect("a token is short enough to encrypt");
        [nonce.as_slice(), &sealed].concat()
    }

    fn decrypt(&self, id: &[u8], sealed: &[u8]) -> Option<String> {
        let (nonce, rest) = sealed.split_first_chunk::<NONCE_LEN>()?;
        let mut rest = rest.to_vec();
        let nonce = Nonce::assume_unique_for_key(*nonce);
        let text = self.key.open_in_place(nonce, Aad::from(id), &mut rest).ok()?;
        String::from_utf8(text.to_vec()).ok()
    }
}

/// 64 hexadecimal digits that can't be guessed.
pub fn random_id() -> String {
    let mut bytes = [0; 32];
    rand::fill(&mut bytes).expect("the system gives random numbers");
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

fn hash(cookie: &str) -> Vec<u8> {
    digest::digest(&digest::SHA256, cookie.as_bytes()).as_ref().to_vec()
}

/// The encryption key: made from the secret, or else kept in the data folder.
fn key(data: &Path, secret: Option<&str>) -> std::io::Result<Vec<u8>> {
    if let Some(secret) = secret {
        return Ok(hash(&format!("harmonious sessions\n{secret}")));
    }
    let path = data.join("secret.key");
    match fs::read(&path) {
        Ok(key) if key.len() == 32 => return Ok(key),
        Ok(_) => {
            return Err(std::io::Error::other(
                "secret.key is damaged; delete it, and everyone signs in again",
            ));
        }
        Err(e) if e.kind() == ErrorKind::NotFound => {}
        Err(e) => return Err(e),
    }
    let mut key = vec![0; 32];
    rand::fill(&mut key).expect("the system gives random numbers");
    let mut options = fs::OpenOptions::new();
    options.write(true).create_new(true);
    #[cfg(unix)]
    std::os::unix::fs::OpenOptionsExt::mode(&mut options, 0o600);
    options.open(&path)?.write_all(&key)?;
    Ok(key)
}

fn now() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |t| t.as_secs() as i64)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::tests::Folder;

    fn session(user: &str) -> Session {
        Session {
            server_url: "http://jellyfin:8096".into(),
            server_name: "Living room".into(),
            server_id: "server".into(),
            user_id: user.into(),
            user_name: user.into(),
            device_id: "device".into(),
            device_name: "Firefox on Linux".into(),
            token: format!("token of {user}"),
        }
    }

    fn token(store: &Store, cookie: &str) -> Option<String> {
        store.find(cookie).unwrap().map(|s| s.token)
    }

    #[test]
    fn sessions_outlive_a_restart() {
        let folder = Folder::new();
        let store = Store::open(&folder.0, None, None).unwrap();
        let (ann, bo) = (store.add(&session("ann")).unwrap(), store.add(&session("bo")).unwrap());
        drop(store);

        let store = Store::open(&folder.0, None, None).unwrap();
        assert_eq!(token(&store, &ann).as_deref(), Some("token of ann"));
        assert_eq!(token(&store, &bo).as_deref(), Some("token of bo"));
        store.remove(&ann).unwrap();
        assert!(token(&store, &ann).is_none());
        assert!(token(&store, &bo).is_some());
    }

    #[test]
    fn another_key_or_server_signs_everyone_out() {
        let folder = Folder::new();
        let (secret, url) = (Some("a secret that is long"), Some("http://jellyfin:8096"));
        let cookie = Store::open(&folder.0, secret, url).unwrap().add(&session("ann")).unwrap();

        assert!(token(&Store::open(&folder.0, secret, url).unwrap(), &cookie).is_some());
        assert!(token(&Store::open(&folder.0, Some("another long secret"), url).unwrap(), &cookie).is_none());
        assert!(token(&Store::open(&folder.0, secret, Some("http://other")).unwrap(), &cookie).is_none());
        assert!(token(&Store::open(&folder.0, secret, None).unwrap(), &cookie).is_none());
    }

    #[test]
    fn neither_cookie_nor_token_is_in_the_database() {
        let folder = Folder::new();
        let store = Store::open(&folder.0, None, None).unwrap();
        let cookie = store.add(&session("ann")).unwrap();
        drop(store);
        let file = fs::read(folder.0.join("harmonious.db")).unwrap();
        for secret in [cookie.as_str(), "token of ann"] {
            assert!(!file.windows(secret.len()).any(|part| part == secret.as_bytes()));
        }
    }

    #[test]
    fn long_unused_sessions_end() {
        let folder = Folder::new();
        let store = Store::open(&folder.0, None, None).unwrap();
        let cookie = store.add(&session("ann")).unwrap();
        store.database().execute("UPDATE sessions SET seen = seen - ?1", [KEEP_SECONDS + DAY]).unwrap();
        assert!(token(&store, &cookie).is_none());
    }
}
