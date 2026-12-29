//! The part of Jellyfin's API that we use, always as the person who is signed in.

use std::{error::Error, time::Duration};

use axum::{
    body::Body,
    http::{HeaderMap, StatusCode, header},
    response::{IntoResponse, Response},
};
use reqwest::{Client, Method, RequestBuilder, redirect::Policy};
use serde::{Deserialize, Serialize, de::DeserializeOwned};

use crate::{
    address::{self, MINIMUM_VERSION},
    formats::plays_as_is,
    library::{Genre, Kind, LibraryItem, Listing, LyricLine, Page},
    music::{Moment, Report, Song},
    problem::Problem,
    store::{Session, random_id},
    test_api::{Album, Track},
};

/// Jellyfin counts time in ticks of 100 nanoseconds.
const TICKS_PER_SECOND: f64 = 10_000_000.0;
const TICKS_PER_MS: f64 = 10_000.0;
/// How many songs are added to a playlist at once. Their IDs are part of the address, and Jellyfin
/// refuses one longer than 8 KB.
const ADDED_AT_ONCE: usize = 100;
/// What every Jellyfin server tells anyone about itself.
const PUBLIC_INFO: &str = "/System/Info/Public";

pub struct Jellyfin {
    client: Client,
    /// Follows redirects, so that http://music.example.com finds the https:// one.
    finder: Client,
}

#[derive(Clone)]
pub struct Server {
    pub url: String,
    pub name: String,
    pub id: String,
    pub quick_connect: bool,
}

/// A browser, as Jellyfin knows it. Jellyfin allows one sign-in per person and device.
#[derive(Clone)]
pub struct Device {
    pub id: String,
    pub name: String,
}

/// What Jellyfin gives for a password or an approved code.
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct SignedIn {
    pub user: User,
    pub access_token: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct User {
    pub id: String,
    pub name: String,
}

/// A Quick Connect code to show, and the secret that goes with it, which stays here.
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Code {
    pub code: String,
    pub secret: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct PublicInfo {
    id: Option<String>,
    server_name: Option<String>,
    version: Option<String>,
    product_name: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Approval {
    authenticated: bool,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct Password<'a> {
    username: &'a str,
    pw: &'a str,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct Secret<'a> {
    secret: &'a str,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct NewPlaylist<'a> {
    name: &'a str,
    ids: &'a [String],
    user_id: &'a str,
    media_type: &'a str,
    /// Otherwise everyone on the server sees it.
    is_public: bool,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Made {
    id: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Items {
    items: Vec<Item>,
    #[serde(default)]
    total_record_count: u32,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Item {
    id: String,
    #[serde(rename = "Type")]
    kind: Option<String>,
    name: Option<String>,
    album_artists: Option<Vec<Artist>>,
    production_year: Option<i32>,
    genres: Option<Vec<String>>,
    child_count: Option<u32>,
    user_data: Option<UserData>,
    album_artist: Option<String>,
    artists: Option<Vec<String>>,
    album: Option<String>,
    album_id: Option<String>,
    album_primary_image_tag: Option<String>,
    media_sources: Option<Vec<MediaSource>>,
    run_time_ticks: Option<i64>,
    normalization_gain: Option<f32>,
    album_normalization_gain: Option<f32>,
    #[serde(default)]
    image_tags: ImageTags,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Artist {
    id: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct UserData {
    #[serde(default)]
    is_favorite: bool,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "PascalCase")]
struct ImageTags {
    primary: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct MediaSource {
    container: Option<String>,
    /// In bits a second.
    bitrate: Option<i64>,
    media_streams: Option<Vec<MediaStream>>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct MediaStream {
    #[serde(rename = "Type")]
    kind: Option<String>,
    codec: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Lyrics {
    #[serde(default)]
    lyrics: Vec<Lyric>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Lyric {
    text: Option<String>,
    start: Option<i64>,
}

impl Lyrics {
    /// None at all if there isn't a single word.
    fn into_lines(self) -> Vec<LyricLine> {
        let line = |lyric: Lyric| LyricLine {
            text: lyric.text.unwrap_or_default().trim().to_owned(),
            start_ms: lyric.start.map(|ticks| ticks as f64 / TICKS_PER_MS),
        };
        let lines: Vec<LyricLine> = self.lyrics.into_iter().map(line).collect();
        if lines.iter().all(|line| line.text.is_empty()) { Vec::new() } else { lines }
    }
}

/// What Jellyfin is told about a song that is playing.
#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct Playing<'a> {
    item_id: &'a str,
    position_ticks: i64,
    is_paused: bool,
    is_muted: bool,
    can_seek: bool,
    play_method: &'a str,
    repeat_mode: &'a str,
    playback_order: &'a str,
}

impl Item {
    /// `can` is what the browser can play; see `formats`.
    fn into_song(self, can: &str) -> Song {
        let source = self.media_sources.as_ref().and_then(|sources| sources.first());
        let mut streams = source.and_then(|s| s.media_streams.as_ref()).into_iter().flatten();
        let codec = streams.find(|s| s.kind.as_deref() == Some("Audio")).and_then(|s| s.codec.as_deref());
        let direct = plays_as_is(source.and_then(|s| s.container.as_deref()), codec, can);
        let bits = source.and_then(|s| s.bitrate).filter(|bits| *bits > 0);
        let kbps = bits.and_then(|bits| u32::try_from(bits / 1000).ok());
        // Most songs have no picture of their own, and borrow their album's.
        let cover = match (&self.album_id, &self.album_primary_image_tag, &self.image_tags.primary) {
            (Some(album), Some(tag), _) => Some(format!("/api/covers/{album}?tag={tag}")),
            (_, _, Some(tag)) => Some(format!("/api/covers/{}?tag={tag}", self.id)),
            _ => None,
        };
        let artists = self.artists.filter(|artists| !artists.is_empty()).map(|artists| artists.join(", "));
        Song {
            id: self.id,
            title: self.name.unwrap_or_default(),
            artist: artists.or(self.album_artist).unwrap_or_default(),
            album: self.album.unwrap_or_default(),
            album_id: self.album_id,
            cover,
            seconds: self.run_time_ticks.unwrap_or(0) as f64 / TICKS_PER_SECOND,
            direct,
            kbps,
            track_gain: self.normalization_gain,
            album_gain: self.album_normalization_gain,
        }
    }

    fn into_library_item(self, can: &str) -> LibraryItem {
        let kind = match self.kind.as_deref() {
            Some("MusicAlbum") => Kind::Album,
            Some("MusicArtist") => Kind::Artist,
            Some("Playlist") => Kind::Playlist,
            _ => Kind::Song,
        };
        let artist_id = self.album_artists.as_ref().and_then(|all| all.first()).map(|a| a.id.clone());
        let genre = self.genres.as_ref().and_then(|all| all.first().cloned());
        let favorite = self.user_data.as_ref().is_some_and(|data| data.is_favorite);
        let (year, count) = (self.production_year, self.child_count);
        if kind == Kind::Song {
            let song = self.into_song(can);
            return LibraryItem {
                id: song.id.clone(),
                kind,
                name: song.title.clone(),
                by: song.artist.clone(),
                artist_id,
                year,
                genre,
                cover: song.cover.clone(),
                count: None,
                favorite,
                song: Some(song),
            };
        }
        LibraryItem {
            cover: self.image_tags.primary.map(|tag| format!("/api/covers/{}?tag={tag}", self.id)),
            id: self.id,
            kind,
            name: self.name.unwrap_or_default(),
            by: self.album_artist.unwrap_or_default(),
            artist_id,
            year,
            genre,
            count,
            favorite,
            song: None,
        }
    }
}

impl Jellyfin {
    pub fn new() -> Result<Self, String> {
        let client = |redirects| {
            let builder = Client::builder().connect_timeout(Duration::from_secs(5)).redirect(redirects);
            builder.build().map_err(|e| e.to_string())
        };
        Ok(Self { client: client(Policy::none())?, finder: client(Policy::limited(5))? })
    }

    /// Finds a supported Jellyfin server at whatever was typed.
    pub async fn connect(&self, typed: &str) -> Result<Server, Problem> {
        let candidates = address::candidates(typed);
        if candidates.is_empty() {
            return Err(Problem::new(StatusCode::BAD_REQUEST, "That doesn't look like a server address."));
        }
        let mut bad_certificate = false;
        for candidate in candidates {
            let request =
                self.finder.get(format!("{candidate}{PUBLIC_INFO}")).timeout(Duration::from_secs(8));
            let answer = match request.send().await {
                Ok(answer) => answer,
                Err(e) => {
                    bad_certificate |= is_about_certificate(&e);
                    continue;
                }
            };
            // Where a redirect led to is the server's real address.
            let Some(url) = answer.url().as_str().strip_suffix(PUBLIC_INFO).map(str::to_owned) else {
                continue;
            };
            let Ok(info) = answer.json::<PublicInfo>().await else { continue };
            if !info.product_name.is_some_and(|name| name.to_lowercase().contains("jellyfin")) {
                continue;
            }
            let version = info.version.unwrap_or_default();
            if !address::is_supported_version(&version) {
                let version = if version.is_empty() { "(unknown version)" } else { version.as_str() };
                return Err(Problem::new(
                    StatusCode::UNPROCESSABLE_ENTITY,
                    format!(
                        "That server runs Jellyfin {version}. Harmonious needs {MINIMUM_VERSION} or newer."
                    ),
                ));
            }
            return Ok(Server {
                name: info.server_name.filter(|name| !name.is_empty()).unwrap_or_else(|| url.clone()),
                id: info.id.unwrap_or_default(),
                quick_connect: self.has_quick_connect(&url).await,
                url,
            });
        }
        Err(Problem::new(
            StatusCode::BAD_GATEWAY,
            if bad_certificate {
                "Harmonious doesn't trust that server's security certificate."
            } else if address::points_at_itself(typed) {
                "No Jellyfin server answered there. If it runs on the same machine as Harmonious, use that \
                 machine's network address instead of localhost."
            } else {
                "No Jellyfin server answered there. Check the address, and that Harmonious can reach it."
            },
        ))
    }

    async fn has_quick_connect(&self, url: &str) -> bool {
        let request = self.client.get(format!("{url}/QuickConnect/Enabled")).timeout(Duration::from_secs(8));
        match request.send().await {
            Ok(answer) => answer.json().await.unwrap_or(false),
            Err(_) => false,
        }
    }

    pub async fn sign_in(
        &self,
        server: &Server,
        device: &Device,
        user: &str,
        password: &str,
    ) -> Result<SignedIn, Problem> {
        let request = self
            .request(Method::POST, &server.url, "/Users/AuthenticateByName", device, None)
            .json(&Password { username: user, pw: password });
        let refused = Problem::new(StatusCode::UNAUTHORIZED, "Wrong username or password.");
        json(request).await.map_err(|fault| fault.unless_refused(refused))
    }

    pub async fn start_quick_connect(&self, server: &Server, device: &Device) -> Result<Code, Problem> {
        let request = self.request(Method::POST, &server.url, "/QuickConnect/Initiate", device, None);
        let refused = Problem::new(StatusCode::CONFLICT, "Quick Connect is turned off on this server.");
        json(request).await.map_err(|fault| fault.unless_refused(refused))
    }

    /// Whether the code that goes with `secret` has been approved on another device.
    pub async fn is_approved(&self, server: &Server, device: &Device, secret: &str) -> Result<bool, Problem> {
        let request = self
            .request(Method::GET, &server.url, "/QuickConnect/Connect", device, None)
            .query(&[("secret", secret)]);
        json::<Approval>(request).await.map(|state| state.authenticated).map_err(Fault::for_code)
    }

    pub async fn use_quick_connect(
        &self,
        server: &Server,
        device: &Device,
        secret: &str,
    ) -> Result<SignedIn, Problem> {
        let request = self
            .request(Method::POST, &server.url, "/Users/AuthenticateWithQuickConnect", device, None)
            .json(&Secret { secret });
        json(request).await.map_err(Fault::for_code)
    }

    /// False only when Jellyfin says the token is no longer valid.
    pub async fn is_still_signed_in(&self, session: &Session) -> bool {
        let request = self.signed(Method::GET, session, "/Users/Me").timeout(Duration::from_secs(5));
        !matches!(request.send().await, Ok(answer) if answer.status() == StatusCode::UNAUTHORIZED)
    }

    /// Tells Jellyfin to drop the token. Signing out here works even if this fails.
    pub async fn sign_out(&self, session: &Session) {
        let request = self.signed(Method::POST, session, "/Sessions/Logout").timeout(Duration::from_secs(8));
        if let Err(e) = request.send().await {
            eprintln!("Couldn't tell Jellyfin about a sign-out: {e}");
        }
    }

    /// Up to 24 albums: a random choice, or those matching `search`.
    pub async fn albums(&self, session: &Session, search: &str) -> Result<Vec<Album>, Problem> {
        let mut query = vec![("includeItemTypes", "MusicAlbum"), ("recursive", "true"), ("limit", "24")];
        if search.is_empty() {
            query.push(("sortBy", "Random"));
        } else {
            query.push(("searchTerm", search));
        }
        let found = self.items(session, &query).await?;
        Ok(found
            .into_iter()
            .map(|item| Album {
                cover: item.image_tags.primary.map(|_| format!("/api/test/cover/{}", item.id)),
                id: item.id,
                name: item.name.unwrap_or_default(),
                by: item.album_artist.unwrap_or_default(),
            })
            .collect())
    }

    /// The songs of an album, in the same order as the TV app.
    pub async fn songs(&self, session: &Session, album: &str, can: &str) -> Result<Vec<Song>, Problem> {
        let found = self.album_items(session, album).await?;
        Ok(found.into_iter().map(|item| item.into_song(can)).collect())
    }

    /// Part of a list of albums, artists, playlists or songs.
    pub async fn page(&self, session: &Session, listing: &Listing) -> Result<Page, Problem> {
        let (path, query) = listing.question()?;
        let request = self.signed(Method::GET, session, &path).query(&query);
        let found: Items = json(request).await.map_err(Fault::for_page)?;
        Ok(Page {
            total: found.total_record_count,
            items: found.items.into_iter().map(|item| item.into_library_item(&listing.can)).collect(),
        })
    }

    pub async fn item(&self, session: &Session, id: &str, can: &str) -> Result<LibraryItem, Problem> {
        let request = self.signed(Method::GET, session, &format!("/Items/{id}"));
        let found: Item = json(request).await.map_err(Fault::for_page)?;
        Ok(found.into_library_item(can))
    }

    pub async fn genres(&self, session: &Session) -> Result<Vec<Genre>, Problem> {
        let request = self.signed(Method::GET, session, "/MusicGenres").query(&[("sortBy", "SortName")]);
        let found: Items = json(request).await.map_err(Fault::for_page)?;
        let genre = |item: Item| Genre { id: item.id, name: item.name.unwrap_or_default() };
        Ok(found.items.into_iter().map(genre).collect())
    }

    pub async fn set_favorite(&self, session: &Session, id: &str, favorite: bool) -> Result<(), Problem> {
        let method = if favorite { Method::POST } else { Method::DELETE };
        done(self.signed(method, session, &format!("/UserFavoriteItems/{id}"))).await
    }

    /// Makes a playlist that only its owner sees, and returns its ID.
    pub async fn create_playlist(
        &self,
        session: &Session,
        name: &str,
        songs: &[String],
    ) -> Result<String, Problem> {
        let wanted = NewPlaylist {
            name,
            ids: songs,
            user_id: &session.user_id,
            media_type: "Audio",
            is_public: false,
        };
        let request = self.signed(Method::POST, session, "/Playlists").json(&wanted);
        json::<Made>(request).await.map(|made| made.id).map_err(Fault::for_page)
    }

    /// Adds songs to the end of a playlist.
    pub async fn add_to_playlist(
        &self,
        session: &Session,
        id: &str,
        songs: &[String],
    ) -> Result<(), Problem> {
        // One after the other, to keep their order.
        for part in songs.chunks(ADDED_AT_ONCE) {
            let query = [("ids", part.join(",")), ("userId", session.user_id.clone())];
            done(self.signed(Method::POST, session, &format!("/Playlists/{id}/Items")).query(&query)).await?;
        }
        Ok(())
    }

    pub async fn lyrics(&self, session: &Session, id: &str) -> Result<Vec<LyricLine>, Problem> {
        match json::<Lyrics>(self.signed(Method::GET, session, &format!("/Audio/{id}/Lyrics"))).await {
            Ok(found) => Ok(found.into_lines()),
            // How Jellyfin says that a song has none.
            Err(Fault::Status(StatusCode::NOT_FOUND)) => Ok(Vec::new()),
            Err(fault) => Err(fault.for_page()),
        }
    }

    /// Songs like this one, which may be among them.
    pub async fn similar(
        &self,
        session: &Session,
        id: &str,
        limit: u32,
        can: &str,
    ) -> Result<Vec<LibraryItem>, Problem> {
        let query = [("limit", limit.to_string()), ("fields", "MediaSources".to_owned())];
        let request = self.signed(Method::GET, session, &format!("/Songs/{id}/InstantMix")).query(&query);
        let found: Items = json(request).await.map_err(Fault::for_page)?;
        let items = found.items.into_iter().map(|item| item.into_library_item(can));
        Ok(items.filter(|item| item.kind == Kind::Song).collect())
    }

    /// The same for the test pages.
    pub async fn tracks(&self, session: &Session, album: &str) -> Result<Vec<Track>, Problem> {
        let found = self.album_items(session, album).await?;
        Ok(found
            .into_iter()
            .map(|item| Track {
                title: item.name.unwrap_or_default(),
                seconds: item.run_time_ticks.unwrap_or(0) as f64 / TICKS_PER_SECOND,
                url: format!("/api/test/audio/{}", item.id),
                track_gain: item.normalization_gain,
                album_gain: item.album_normalization_gain,
            })
            .collect())
    }

    async fn album_items(&self, session: &Session, album: &str) -> Result<Vec<Item>, Problem> {
        let query = [
            ("parentId", album),
            ("includeItemTypes", "Audio"),
            ("recursive", "true"),
            ("sortBy", "ParentIndexNumber,IndexNumber,SortName"),
            ("fields", "MediaSources"),
        ];
        self.items(session, &query).await
    }

    pub async fn cover(&self, session: &Session, id: &str, width: u32, headers: &HeaderMap) -> Response {
        let request = self.signed(Method::GET, session, &format!("/Items/{id}/Images/Primary"));
        pass_on(request.query(&[("maxWidth", width)]), headers).await
    }

    /// The song's own file, unconverted.
    pub async fn audio(&self, session: &Session, id: &str, headers: &HeaderMap) -> Response {
        let request = self.signed(Method::GET, session, &format!("/Audio/{id}/stream"));
        pass_on(request.query(&[("static", "true")]), headers).await
    }

    /// The song converted to a format every browser plays, beginning `from` seconds into it. This is
    /// one long stream that can't be sought in: seeking means asking again.
    pub async fn converted(
        &self,
        session: &Session,
        id: &str,
        from: f64,
        lossless: bool,
        kbps: u32,
    ) -> Response {
        let codec = if lossless { "flac" } else { "mp3" };
        let ticks = ticks(from).to_string();
        let bits = (kbps * 1000).to_string();
        // Jellyfin names its converted file after this and the song, but not after where it begins.
        // With one ID for all, a second request would get the file of the first.
        let stream = random_id();
        let mut query = vec![
            ("audioCodec", codec),
            ("maxAudioChannels", "2"),
            ("startTimeTicks", ticks.as_str()),
            ("deviceId", session.device_id.as_str()),
            ("playSessionId", stream.as_str()),
        ];
        if !lossless {
            query.push(("audioBitRate", bits.as_str()));
        }
        let request = self.signed(Method::GET, session, &format!("/Audio/{id}/stream.{codec}"));
        pass_on(request.query(&query), &HeaderMap::new()).await
    }

    /// Jellyfin counts a play when a song starts.
    pub async fn report(&self, session: &Session, report: &Report) -> Result<(), Problem> {
        let path = match report.moment {
            Moment::Start => "/Sessions/Playing",
            Moment::Progress => "/Sessions/Playing/Progress",
            Moment::Stop => "/Sessions/Playing/Stopped",
        };
        let playing = Playing {
            item_id: &report.song_id,
            position_ticks: ticks(report.seconds),
            is_paused: report.paused,
            is_muted: false,
            can_seek: true,
            play_method: if report.converted { "Transcode" } else { "DirectPlay" },
            repeat_mode: "RepeatNone",
            playback_order: "Default",
        };
        done(self.signed(Method::POST, session, path).json(&playing)).await
    }

    async fn items(&self, session: &Session, query: &[(&str, &str)]) -> Result<Vec<Item>, Problem> {
        let refused = Problem::new(StatusCode::UNAUTHORIZED, "Jellyfin has signed you out.");
        let request = self.signed(Method::GET, session, "/Items").query(query);
        let found: Items = json(request).await.map_err(|fault| fault.unless_refused(refused))?;
        Ok(found.items)
    }

    fn signed(&self, method: Method, session: &Session, path: &str) -> RequestBuilder {
        let device = Device { id: session.device_id.clone(), name: session.device_name.clone() };
        self.request(method, &session.server_url, path, &device, Some(&session.token))
    }

    fn request(
        &self,
        method: Method,
        url: &str,
        path: &str,
        device: &Device,
        token: Option<&str>,
    ) -> RequestBuilder {
        let mut who = format!(
            "MediaBrowser Client=\"Harmonious Web\", Device=\"{}\", DeviceId=\"{}\", Version=\"{}\"",
            device.name,
            device.id,
            env!("CARGO_PKG_VERSION"),
        );
        if let Some(token) = token {
            who.push_str(&format!(", Token=\"{token}\""));
        }
        self.client.request(method, format!("{url}{path}")).header(header::AUTHORIZATION, who)
    }
}

/// Jellyfin's way of counting time. Nonsense such as a negative number becomes the start.
fn ticks(seconds: f64) -> i64 {
    (seconds.max(0.0) * TICKS_PER_SECOND) as i64
}

/// Why Jellyfin gave no usable answer.
enum Fault {
    Unreachable(reqwest::Error),
    Status(StatusCode),
    NotUnderstood,
}

impl Fault {
    /// `refused` if Jellyfin said no, and otherwise what went wrong.
    fn unless_refused(self, refused: Problem) -> Problem {
        match self {
            Self::Status(StatusCode::UNAUTHORIZED) => refused,
            Self::Status(status) => {
                Problem::new(StatusCode::BAD_GATEWAY, format!("Jellyfin refused ({}).", status.as_u16()))
            }
            Self::NotUnderstood => Problem::new(
                StatusCode::BAD_GATEWAY,
                "Jellyfin gave an answer Harmonious doesn't understand.",
            ),
            Self::Unreachable(e) => {
                // The address stays in the log, as not every visitor should learn it.
                eprintln!("Couldn't reach Jellyfin: {e}");
                Problem::new(StatusCode::BAD_GATEWAY, "Harmonious couldn't reach the Jellyfin server.")
            }
        }
    }

    /// For what only someone who is signed in can ask.
    fn for_page(self) -> Problem {
        match self {
            Self::Status(StatusCode::NOT_FOUND) => {
                Problem::new(StatusCode::NOT_FOUND, "Jellyfin doesn't have this, or no longer does.")
            }
            Self::Status(StatusCode::FORBIDDEN) => {
                Problem::new(StatusCode::FORBIDDEN, "Your Jellyfin account isn't allowed to do that.")
            }
            other => {
                other.unless_refused(Problem::new(StatusCode::UNAUTHORIZED, "Jellyfin has signed you out."))
            }
        }
    }

    /// Jellyfin forgets a code after a few minutes, and answers "not found" from then on.
    fn for_code(self) -> Problem {
        match self {
            Self::Status(status) if status.is_client_error() => code_expired(),
            other => other.unless_refused(code_expired()),
        }
    }
}

/// The interface knows by the status that it has to ask for a new code.
pub fn code_expired() -> Problem {
    Problem::new(StatusCode::GONE, "This code has expired. Get a new one.")
}

async fn json<T: DeserializeOwned>(request: RequestBuilder) -> Result<T, Fault> {
    let answer = request.timeout(Duration::from_secs(20)).send().await.map_err(Fault::Unreachable)?;
    if !answer.status().is_success() {
        return Err(Fault::Status(answer.status()));
    }
    answer.json().await.map_err(|_| Fault::NotUnderstood)
}

/// For requests whose answer says nothing more than that it worked.
async fn done(request: RequestBuilder) -> Result<(), Problem> {
    let fault = match request.timeout(Duration::from_secs(10)).send().await {
        Ok(answer) if answer.status().is_success() => return Ok(()),
        Ok(answer) => Fault::Status(answer.status()),
        Err(e) => Fault::Unreachable(e),
    };
    Err(fault.for_page())
}

/// Sends on the answer as it arrives, without holding it in memory.
async fn pass_on(mut request: RequestBuilder, headers: &HeaderMap) -> Response {
    for name in [header::RANGE, header::IF_RANGE] {
        if let Some(value) = headers.get(&name) {
            request = request.header(name, value);
        }
    }
    let answer = match request.send().await {
        Ok(answer) => answer,
        Err(e) => {
            let refused = Problem::new(StatusCode::UNAUTHORIZED, "Jellyfin has signed you out.");
            return Fault::Unreachable(e).unless_refused(refused).into_response();
        }
    };
    let mut response = Response::builder().status(answer.status());
    for name in [
        header::CONTENT_TYPE,
        header::CONTENT_LENGTH,
        header::CONTENT_RANGE,
        header::ACCEPT_RANGES,
        header::ETAG,
        header::LAST_MODIFIED,
    ] {
        if let Some(value) = answer.headers().get(&name) {
            response = response.header(name, value);
        }
    }
    response
        .body(Body::from_stream(answer.bytes_stream()))
        .unwrap_or_else(|_| StatusCode::BAD_GATEWAY.into_response())
}

fn is_about_certificate(error: &reqwest::Error) -> bool {
    let mut cause = error.source();
    while let Some(e) = cause {
        if e.to_string().contains("certificate") {
            return true;
        }
        cause = e.source();
    }
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_an_item_with_parts_missing() {
        let item: Item =
            serde_json::from_str(r#"{"Id":"a","ImageTags":{},"NormalizationGain":-7.5}"#).unwrap();
        assert_eq!(item.normalization_gain, Some(-7.5));
        assert!(item.image_tags.primary.is_none());
        let song = item.into_song("flac/flac");
        assert!(!song.direct && song.cover.is_none() && song.artist.is_empty());
    }

    #[test]
    fn describes_a_song_to_the_player() {
        let item: Item = serde_json::from_str(
            r#"{"Id":"a","Name":"One","Artists":["Ann","Bo"],"AlbumArtist":"Ann","Album":"First",
                "AlbumId":"b","AlbumPrimaryImageTag":"t","RunTimeTicks":2000000000,
                "MediaSources":[{"Container":"flac","Bitrate":903500,"MediaStreams":[
                    {"Type":"EmbeddedImage","Codec":"mjpeg"},{"Type":"Audio","Codec":"flac"}]}]}"#,
        )
        .unwrap();
        let song = item.into_song("flac/flac");
        assert!(song.direct);
        assert_eq!(song.kbps, Some(903));
        assert_eq!((song.artist.as_str(), song.seconds), ("Ann, Bo", 200.0));
        assert_eq!(song.cover.as_deref(), Some("/api/covers/b?tag=t"));
    }

    #[test]
    fn describes_items_to_the_pages() {
        let item = |text: &str| serde_json::from_str::<Item>(text).unwrap().into_library_item("");
        let album = item(
            r#"{"Id":"a","Type":"MusicAlbum","Name":"First","AlbumArtist":"Ann","ProductionYear":1998,
                "AlbumArtists":[{"Name":"Ann","Id":"n"}],"Genres":["Folk","Jazz"],
                "UserData":{"IsFavorite":true},"ImageTags":{"Primary":"t"}}"#,
        );
        assert_eq!((album.kind, album.year, album.favorite), (Kind::Album, Some(1998), true));
        assert_eq!((album.artist_id.as_deref(), album.genre.as_deref()), (Some("n"), Some("Folk")));
        assert_eq!(album.cover.as_deref(), Some("/api/covers/a?tag=t"));
        assert!(album.song.is_none());
        let song = item(r#"{"Id":"s","Type":"Audio","Name":"One","AlbumArtist":"Ann"}"#);
        assert_eq!((song.kind, song.by.as_str()), (Kind::Song, "Ann"));
        assert!(song.song.is_some() && !song.favorite);
    }

    #[test]
    fn reads_lyrics() {
        let lines = |text: &str| serde_json::from_str::<Lyrics>(text).unwrap().into_lines();
        let timed = lines(
            r#"{"Metadata":{},"Lyrics":[{"Text":" One ","Start":15000000},{"Text":"","Start":20000000}]}"#,
        );
        assert_eq!(timed[0], LyricLine { text: "One".into(), start_ms: Some(1500.0) });
        assert_eq!(timed[1], LyricLine { text: String::new(), start_ms: Some(2000.0) });
        assert_eq!(lines(r#"{"Lyrics":[{"Text":"One"}]}"#)[0].start_ms, None);
        assert!(lines(r#"{"Lyrics":[{"Text":" "},{}]}"#).is_empty());
    }

    #[test]
    fn time_is_counted_in_ticks() {
        assert_eq!(ticks(1.5), 15_000_000);
        assert_eq!((ticks(-3.0), ticks(f64::NAN)), (0, 0));
    }
}
