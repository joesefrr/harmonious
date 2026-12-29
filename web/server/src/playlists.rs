//! Making playlists in Jellyfin, and adding songs to them.

use std::sync::Arc;

use axum::{
    Json, Router,
    extract::{Path, State},
    http::StatusCode,
    routing::post,
};
use serde::{Deserialize, Serialize};

use crate::{
    app::App,
    music::{allowed, is_item_id, signed_in},
    problem::Problem,
    visitor::Visitor,
};

/// The most songs that are added in one go.
const MOST: usize = 5000;
const LONGEST_NAME: usize = 200;

#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct NewPlaylist {
    name: String,
    /// The IDs of its first songs, in order. There may be none.
    songs: Vec<String>,
}

#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct MoreSongs {
    songs: Vec<String>,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct MadePlaylist {
    id: String,
}

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new().route("/playlists", post(create)).route("/playlists/{id}/songs", post(add))
}

async fn create(
    State(app): Shared,
    visitor: Visitor,
    Json(wanted): Json<NewPlaylist>,
) -> Result<Json<MadePlaylist>, Problem> {
    let session = signed_in(&app, &visitor)?;
    let name = name(&wanted.name)?;
    check(&wanted.songs)?;
    let id = app.jellyfin.create_playlist(&session, name, &wanted.songs).await?;
    Ok(Json(MadePlaylist { id }))
}

async fn add(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Json(more): Json<MoreSongs>,
) -> Result<StatusCode, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    check(&more.songs)?;
    app.jellyfin.add_to_playlist(&session, &id, &more.songs).await?;
    Ok(StatusCode::NO_CONTENT)
}

fn name(typed: &str) -> Result<&str, Problem> {
    let name = typed.trim();
    if name.is_empty() {
        return Err(Problem::new(StatusCode::BAD_REQUEST, "Give the playlist a name."));
    }
    if name.chars().count() > LONGEST_NAME {
        return Err(Problem::new(StatusCode::BAD_REQUEST, "That name is too long."));
    }
    Ok(name)
}

fn check(songs: &[String]) -> Result<(), Problem> {
    if songs.len() > MOST {
        let message = format!("No more than {MOST} songs can be added at once.");
        return Err(Problem::new(StatusCode::BAD_REQUEST, message));
    }
    if songs.iter().any(|id| !is_item_id(id)) {
        return Err(Problem::new(StatusCode::BAD_REQUEST, "There is no such song."));
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn names_are_trimmed_and_needed() {
        assert_eq!(name("  Late drive ").unwrap(), "Late drive");
        assert!(name("   ").is_err());
        assert!(name(&"é".repeat(LONGEST_NAME)).is_ok());
        assert!(name(&"é".repeat(LONGEST_NAME + 1)).is_err());
    }

    #[test]
    fn only_songs_are_added() {
        let song = "0123456789abcdef0123456789abcdef".to_owned();
        assert!(check(&[]).is_ok());
        assert!(check(&[song.clone(), song.clone()]).is_ok());
        assert!(check(&[song.clone(), "a,b".into()]).is_err());
        assert!(check(&vec![song; MOST + 1]).is_err());
    }
}
