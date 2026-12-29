//! Signing in and out.
//!
//! The browser gets a cookie that its pages can't read. Jellyfin's token never leaves the server.

use std::{
    collections::HashMap,
    sync::{Arc, Mutex, MutexGuard, PoisonError},
    time::{Duration, Instant},
};

use axum::{
    Json, Router,
    extract::{Path, State},
    http::{HeaderMap, HeaderValue, StatusCode, header},
    response::{IntoResponse, Response},
    routing::{get, post},
};
use serde::{Deserialize, Serialize};

use crate::{
    app::App,
    jellyfin::{Device, Server, SignedIn, code_expired},
    problem::Problem,
    store::{Session, random_id},
    visitor::Visitor,
};

/// Longer than Jellyfin keeps a code.
const CODE_LASTS: Duration = Duration::from_secs(15 * 60);

/// What the page needs to know first.
#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
struct Status {
    /// Whether the Jellyfin server is set in Docker, so that nobody is asked for it.
    fixed_server: bool,
    account: Option<Account>,
}

/// Who is signed in.
#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
struct Account {
    user_name: String,
    server_name: String,
}

#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct FindServer {
    /// As typed. Ignored when the server is fixed.
    address: Option<String>,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
struct ServerInfo {
    /// The address that worked; null when the server is fixed, as visitors needn't know it.
    address: Option<String>,
    name: String,
    quick_connect: bool,
    /// Whether Harmonious reaches it over HTTPS.
    encrypted: bool,
}

#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
struct PasswordSignIn {
    address: Option<String>,
    user_name: String,
    password: String,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct QuickConnectCode {
    /// What to ask about this code with.
    id: String,
    /// What to show.
    code: String,
}

/// Codes that are being shown, by the ID their browser knows them by.
#[derive(Default)]
pub struct Waiting(Mutex<HashMap<String, WaitingCode>>);

#[derive(Clone)]
struct WaitingCode {
    server: Server,
    device: Device,
    secret: String,
    since: Instant,
}

impl Waiting {
    fn codes(&self) -> MutexGuard<'_, HashMap<String, WaitingCode>> {
        let mut codes = self.0.lock().unwrap_or_else(PoisonError::into_inner);
        codes.retain(|_, code| code.since.elapsed() < CODE_LASTS);
        codes
    }
}

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new()
        .route("/status", get(status))
        .route("/server", post(find_server))
        .route("/sign-in", post(sign_in))
        .route("/quick-connect", post(start_quick_connect))
        .route("/quick-connect/{id}", post(check_quick_connect))
        .route("/sign-out", post(sign_out))
}

async fn status(State(app): Shared, visitor: Visitor) -> Result<Response, Problem> {
    let fixed_server = app.config.jellyfin_url.is_some();
    let signed_out = || Json(Status { fixed_server, account: None });
    let Some(cookie) = &visitor.session else { return Ok(signed_out().into_response()) };
    let Some(session) = app.session(&visitor)? else {
        return Ok((set_cookies([visitor.forget_session()]), signed_out()).into_response());
    };
    if !app.jellyfin.is_still_signed_in(&session).await {
        app.store.remove(cookie).map_err(broken)?;
        return Ok((set_cookies([visitor.forget_session()]), signed_out()).into_response());
    }
    app.store.touch(cookie).map_err(broken)?;
    let account = Some(account(&session));
    Ok((set_cookies([visitor.keep_session(cookie)]), Json(Status { fixed_server, account })).into_response())
}

async fn find_server(
    State(app): Shared,
    visitor: Visitor,
    Json(asked): Json<FindServer>,
) -> Result<Json<ServerInfo>, Problem> {
    let fixed = app.config.jellyfin_url.is_some();
    if !fixed {
        app.lookups.take(visitor.ip)?;
    }
    let server = app.server(asked.address.as_deref()).await?;
    Ok(Json(ServerInfo {
        encrypted: server.url.starts_with("https://"),
        address: (!fixed).then_some(server.url),
        name: server.name,
        quick_connect: server.quick_connect,
    }))
}

async fn sign_in(
    State(app): Shared,
    visitor: Visitor,
    Json(asked): Json<PasswordSignIn>,
) -> Result<Response, Problem> {
    let user = asked.user_name.trim();
    if user.is_empty() {
        return Err(Problem::new(StatusCode::BAD_REQUEST, "Enter your username."));
    }
    app.guesses.take(visitor.ip)?;
    let server = app.server(asked.address.as_deref()).await?;
    let device = device(&visitor);
    let signed_in = app.jellyfin.sign_in(&server, &device, user, &asked.password).await?;
    app.guesses.give_back(visitor.ip);
    welcome(&app, &visitor, server, device, signed_in)
}

async fn start_quick_connect(
    State(app): Shared,
    visitor: Visitor,
    Json(asked): Json<FindServer>,
) -> Result<Response, Problem> {
    app.lookups.take(visitor.ip)?;
    let server = app.server(asked.address.as_deref()).await?;
    let device = device(&visitor);
    let code = app.jellyfin.start_quick_connect(&server, &device).await?;
    let id = random_id();
    let cookies = set_cookies([visitor.keep_device(&device.id)]);
    let waiting = WaitingCode { server, device, secret: code.secret, since: Instant::now() };
    app.waiting.codes().insert(id.clone(), waiting);
    Ok((cookies, Json(QuickConnectCode { id, code: code.code })).into_response())
}

/// Answers with null until the code has been approved, and then signs in.
async fn check_quick_connect(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
) -> Result<Response, Problem> {
    let waiting = app.waiting.codes().get(&id).cloned();
    let Some(WaitingCode { server, device, secret, .. }) = waiting else { return Err(code_expired()) };
    if !app.jellyfin.is_approved(&server, &device, &secret).await? {
        return Ok(Json(None::<Account>).into_response());
    }
    // A code works once, so only one of several requests may use it.
    if app.waiting.codes().remove(&id).is_none() {
        return Err(code_expired());
    }
    let signed_in = app.jellyfin.use_quick_connect(&server, &device, &secret).await?;
    welcome(&app, &visitor, server, device, signed_in)
}

async fn sign_out(State(app): Shared, visitor: Visitor) -> Result<Response, Problem> {
    if let Some(cookie) = &visitor.session {
        let session = app.session(&visitor)?;
        app.store.remove(cookie).map_err(broken)?;
        if let Some(session) = session {
            app.jellyfin.sign_out(&session).await;
        }
    }
    Ok((set_cookies([visitor.forget_session()]), StatusCode::NO_CONTENT).into_response())
}

/// Keeps the new session and gives the browser its cookies.
fn welcome(
    app: &Arc<App>,
    visitor: &Visitor,
    server: Server,
    device: Device,
    signed_in: SignedIn,
) -> Result<Response, Problem> {
    let session = Session {
        server_url: server.url,
        server_name: server.name,
        server_id: server.id,
        user_id: signed_in.user.id,
        user_name: signed_in.user.name,
        device_id: device.id,
        device_name: device.name,
        token: signed_in.access_token,
    };
    let before = app.session(visitor)?;
    let cookie = app.store.add(&session).map_err(broken)?;
    if let Some(old) = &visitor.session {
        app.store.remove(old).map_err(broken)?;
    }
    // Whoever used this browser before is signed out of Jellyfin too, but nobody has to wait for it.
    if let Some(before) = before.filter(|b| b.token != session.token) {
        let app = app.clone();
        tokio::spawn(async move { app.jellyfin.sign_out(&before).await });
    }
    let cookies = set_cookies([visitor.keep_session(&cookie), visitor.keep_device(&session.device_id)]);
    Ok((cookies, Json(account(&session))).into_response())
}

impl App {
    /// The session of whoever is asking, if they are signed in.
    pub fn session(&self, visitor: &Visitor) -> Result<Option<Session>, Problem> {
        match &visitor.session {
            Some(cookie) => self.store.find(cookie).map_err(broken),
            None => Ok(None),
        }
    }

    /// The server set in Docker, or else the one at the address that was typed.
    async fn server(&self, typed: Option<&str>) -> Result<Server, Problem> {
        let Some(url) = &self.config.jellyfin_url else {
            return self.jellyfin.connect(typed.unwrap_or_default()).await;
        };
        self.jellyfin.connect(url).await.map_err(|problem| {
            eprintln!("JELLYFIN_URL is {url}. {}", problem.message);
            if problem.status == StatusCode::BAD_GATEWAY {
                Problem::new(
                    problem.status,
                    "Harmonious can't reach its Jellyfin server. The container's log says more.",
                )
            } else {
                problem
            }
        })
    }
}

fn account(session: &Session) -> Account {
    Account { user_name: session.user_name.clone(), server_name: session.server_name.clone() }
}

/// Each browser is a device of its own. Sharing one ID would let people sign each other out.
fn device(visitor: &Visitor) -> Device {
    Device { id: visitor.device.clone().unwrap_or_else(random_id), name: visitor.device_name.clone() }
}

fn set_cookies<const N: usize>(cookies: [HeaderValue; N]) -> HeaderMap {
    cookies.into_iter().map(|cookie| (header::SET_COOKIE, cookie)).collect()
}

pub fn broken(error: rusqlite::Error) -> Problem {
    eprintln!("Problem with the database: {error}");
    Problem::new(StatusCode::INTERNAL_SERVER_ERROR, "Harmonious couldn't use its database.")
}
