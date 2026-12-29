//! What each person has chosen: their settings, and the picture behind their pages.
//!
//! What the settings mean is up to the interface, which checks every value it reads: see
//! preferences.ts. Here they are only kept.

use std::sync::Arc;

use axum::{
    Json, Router,
    body::Bytes,
    extract::State,
    http::{StatusCode, header},
    response::{IntoResponse, Response},
    routing::get,
};
use serde_json::{Map, Value};

use crate::{accounts::broken, app::App, music::signed_in, problem::Problem, visitor::Visitor};

/// How every JPEG file begins. The interface turns whatever was chosen into one.
const JPEG: [u8; 3] = [0xFF, 0xD8, 0xFF];

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new()
        .route("/settings", get(settings).post(change))
        .route("/picture", get(picture).post(keep_picture))
}

/// Only what differs from the defaults, which the interface knows.
async fn settings(State(app): Shared, visitor: Visitor) -> Result<Json<Map<String, Value>>, Problem> {
    let session = signed_in(&app, &visitor)?;
    app.store.settings(&session).map(Json).map_err(broken)
}

/// Takes only what has changed, so that two open browsers don't undo each other's choices. Null
/// brings back a default.
async fn change(
    State(app): Shared,
    visitor: Visitor,
    Json(changes): Json<Map<String, Value>>,
) -> Result<StatusCode, Problem> {
    let session = signed_in(&app, &visitor)?;
    if app.store.change_settings(&session, changes).map_err(broken)? {
        Ok(StatusCode::NO_CONTENT)
    } else {
        Err(Problem::new(StatusCode::PAYLOAD_TOO_LARGE, "There is no room for more settings."))
    }
}

async fn picture(State(app): Shared, visitor: Visitor) -> Result<Response, Problem> {
    let session = signed_in(&app, &visitor)?;
    let picture = app.store.picture(&session).map_err(broken)?;
    let picture = picture.ok_or_else(|| Problem::new(StatusCode::NOT_FOUND, "There is no picture."))?;
    // The interface asks for another address after every change.
    let headers = [(header::CONTENT_TYPE, "image/jpeg"), (header::CACHE_CONTROL, "private, max-age=2592000")];
    Ok((headers, picture).into_response())
}

/// Axum refuses anything over 2 MB.
async fn keep_picture(State(app): Shared, visitor: Visitor, picture: Bytes) -> Result<StatusCode, Problem> {
    let session = signed_in(&app, &visitor)?;
    if !picture.starts_with(&JPEG) {
        return Err(Problem::new(StatusCode::BAD_REQUEST, "That isn't a picture Harmonious can use."));
    }
    app.store.keep_picture(&session, &picture).map_err(broken)?;
    Ok(StatusCode::NO_CONTENT)
}
