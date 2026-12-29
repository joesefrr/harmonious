//! What the W0 test pages ask for: albums, songs, covers and sound. Goes away with those pages.
//!
//! The music is that of whoever is signed in. Without a sign-in there are only the built-in sounds.

use std::sync::Arc;

use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    routing::get,
};
use serde::{Deserialize, Serialize};

use crate::{app::App, problem::Problem, range, tones, visitor::Visitor};

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
pub struct Album {
    pub id: String,
    pub name: String,
    pub by: String,
    pub cover: Option<String>,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
pub struct Track {
    pub title: String,
    pub seconds: f64,
    pub url: String,
    pub track_gain: Option<f32>,
    pub album_gain: Option<f32>,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct Albums {
    /// Whether someone is signed in, even if Jellyfin didn't answer.
    connected: bool,
    problem: Option<String>,
    albums: Vec<Album>,
}

#[derive(Deserialize)]
struct Search {
    #[serde(default)]
    search: String,
}

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new()
        .route("/albums", get(albums))
        .route("/albums/{id}", get(tracks))
        .route("/cover/{id}", get(cover))
        .route("/audio/{id}", get(audio))
        .route("/tone/{album}/{song}", get(tone))
}

async fn albums(
    State(app): Shared,
    visitor: Visitor,
    Query(query): Query<Search>,
) -> Result<Json<Albums>, Problem> {
    let session = app.session(&visitor)?;
    let mut found = Albums { connected: session.is_some(), problem: None, albums: Vec::new() };
    if let Some(session) = session {
        match app.jellyfin.albums(&session, query.search.trim()).await {
            Ok(albums) => found.albums = albums,
            Err(problem) => found.problem = Some(problem.message),
        }
    }
    found.albums.extend(tones::albums());
    Ok(Json(found))
}

async fn tracks(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
) -> Result<Json<Vec<Track>>, Problem> {
    if let Some(tracks) = tones::tracks(&id) {
        return Ok(Json(tracks));
    }
    check_id(&id)?;
    let session = app.session(&visitor)?.ok_or_else(signed_out)?;
    app.jellyfin.tracks(&session, &id).await.map(Json)
}

async fn cover(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    headers: HeaderMap,
) -> Result<Response, Problem> {
    check_id(&id)?;
    let session = app.session(&visitor)?.ok_or_else(signed_out)?;
    Ok(app.jellyfin.cover(&session, &id, &headers).await)
}

async fn audio(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    headers: HeaderMap,
) -> Result<Response, Problem> {
    check_id(&id)?;
    let session = app.session(&visitor)?.ok_or_else(signed_out)?;
    Ok(app.jellyfin.audio(&session, &id, &headers).await)
}

fn signed_out() -> Problem {
    Problem::new(StatusCode::UNAUTHORIZED, "You are signed out.")
}

async fn tone(Path((album, song)): Path<(String, usize)>, headers: HeaderMap) -> Response {
    match tones::wav(&album, song) {
        Some(file) => range::respond(&headers, "audio/wav", file),
        None => StatusCode::NOT_FOUND.into_response(),
    }
}

/// Jellyfin's IDs are 32 hexadecimal digits. Nothing else gets into an address we ask for, so the
/// proxy can't be used to fetch other things.
fn check_id(id: &str) -> Result<(), Problem> {
    if is_item_id(id) { Ok(()) } else { Err(Problem::new(StatusCode::NOT_FOUND, "There is no such item.")) }
}

fn is_item_id(id: &str) -> bool {
    id.len() == 32 && id.bytes().all(|b| b.is_ascii_hexdigit())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_item_ids_are_passed_on() {
        assert!(is_item_id("0123456789abcdef0123456789ABCDEF"));
        assert!(!is_item_id("0123456789abcdef0123456789abcde"));
        assert!(!is_item_id("../../System/Info?aaaaaaaaaaaaaa"));
        assert!(!is_item_id(""));
    }
}
