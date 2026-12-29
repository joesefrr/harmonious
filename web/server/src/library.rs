//! What the pages ask for: lists of music, one item of it, genres, favorites, and the words of a song.

use std::sync::Arc;

use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::StatusCode,
    routing::{get, post},
};
use serde::{Deserialize, Serialize};

use crate::{
    app::App,
    music::{Song, allowed, is_item_id, signed_in},
    problem::Problem,
    visitor::Visitor,
};

/// The most items in one answer, which is also the most songs that are queued in one go.
const MOST: u32 = 500;

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "lowercase")]
pub enum Kind {
    Album,
    Artist,
    Playlist,
    Song,
}

/// An album, artist, playlist or song in a list.
#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
pub struct LibraryItem {
    pub id: String,
    pub kind: Kind,
    pub name: String,
    /// Who an album or song is by.
    pub by: String,
    /// The artist whose page it is on.
    pub artist_id: Option<String>,
    pub year: Option<i32>,
    pub genre: Option<String>,
    /// Takes a `width` as well, in pixels.
    pub cover: Option<String>,
    /// How many songs a playlist holds.
    pub count: Option<u32>,
    pub favorite: bool,
    /// What the player needs, for songs only.
    pub song: Option<Song>,
}

/// Part of a list.
#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
pub struct Page {
    pub items: Vec<LibraryItem>,
    /// How many there are altogether.
    pub total: u32,
}

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
pub struct Genre {
    pub id: String,
    pub name: String,
}

/// One line of a song's words.
#[derive(Debug, PartialEq, Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
pub struct LyricLine {
    /// Empty where nothing is sung.
    pub text: String,
    /// When it is sung, in milliseconds; null where the lyrics aren't timed.
    pub start_ms: Option<f64>,
}

#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
struct Favorite {
    favorite: bool,
}

#[derive(Clone, Copy, Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "kebab-case")]
pub enum List {
    Albums,
    Artists,
    Playlists,
    Songs,
    AlbumSongs,
    ArtistAlbums,
    ArtistSongs,
    PlaylistSongs,
}

/// Only for whole lists. What belongs to an album, artist or playlist has an order of its own.
#[derive(Clone, Copy, Default, Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "lowercase")]
pub enum Sort {
    #[default]
    Name,
    Artist,
    Newest,
    /// What came to the server last.
    Added,
    /// The most played first, without those never played.
    Played,
    /// What was played last.
    Recent,
    Random,
}

/// What to list. The interface has the same in api.ts.
#[derive(Deserialize)]
pub struct Listing {
    list: List,
    /// The album, artist or playlist whose items are wanted.
    of: Option<String>,
    #[serde(default)]
    start: u32,
    limit: Option<u32>,
    #[serde(default)]
    sort: Sort,
    /// The ID of a genre.
    genre: Option<String>,
    /// The first year of ten, such as 1990.
    decade: Option<u16>,
    search: Option<String>,
    #[serde(default)]
    favorites: bool,
    /// Only what is sorted before this letter. The total then says where the letter begins.
    before: Option<char>,
    /// See `formats`.
    #[serde(default)]
    pub can: String,
}

#[derive(Deserialize)]
struct Playable {
    #[serde(default)]
    can: String,
}

#[derive(Deserialize)]
struct Similar {
    #[serde(default)]
    limit: u32,
    #[serde(default)]
    can: String,
}

/// A path of Jellyfin's API, and the values to send with it.
pub type Question = (String, Vec<(&'static str, String)>);

impl Listing {
    /// How to ask Jellyfin for this, with the same queries and orders as the TV app.
    pub fn question(&self) -> Result<Question, Problem> {
        let id = |id: &Option<String>| match id {
            Some(id) if is_item_id(id) => Ok(id.clone()),
            _ => Err(Problem::new(StatusCode::BAD_REQUEST, "There is no such list.")),
        };
        let limit = self.limit.unwrap_or(60).clamp(1, MOST);
        let mut query = vec![("startIndex", self.start.to_string()), ("limit", limit.to_string())];
        let (kind, fields) = match self.list {
            List::Albums | List::ArtistAlbums => ("MusicAlbum", "Genres"),
            List::Artists => ("MusicArtist", "Genres"),
            List::Playlists => ("Playlist", "ChildCount"),
            List::Songs | List::AlbumSongs | List::ArtistSongs | List::PlaylistSongs => {
                ("Audio", "MediaSources")
            }
        };
        query.push(("fields", fields.to_owned()));
        // A playlist has its own order, and Jellyfin its own address for it.
        if let List::PlaylistSongs = self.list {
            return Ok((format!("/Playlists/{}/Items", id(&self.of)?), query));
        }

        let (by, directions) = self.order();
        query.push(("sortBy", by.to_owned()));
        query.push(("sortOrder", directions.to_owned()));
        match self.list {
            List::AlbumSongs => query.push(("parentId", id(&self.of)?)),
            List::ArtistAlbums | List::ArtistSongs => query.push(("albumArtistIds", id(&self.of)?)),
            _ => {}
        }
        if self.genre.is_some() {
            query.push(("genreIds", id(&self.genre)?));
        }
        if let Some(first) = self.decade {
            let years: Vec<String> = (0..10).map(|n| first.saturating_add(n).to_string()).collect();
            query.push(("years", years.join(",")));
        }
        if let Some(search) = self.search.as_deref().map(str::trim).filter(|search| !search.is_empty()) {
            query.push(("searchTerm", search.to_owned()));
        }
        if self.favorites {
            query.push(("isFavorite", "true".to_owned()));
        }
        if let Some(letter) = self.before {
            query.push(("nameLessThan", letter.to_string()));
        }
        // Only artists who have albums, not everyone who sings along on a song.
        if let List::Artists = self.list {
            return Ok(("/Artists/AlbumArtists".to_owned(), query));
        }
        if let Sort::Played | Sort::Recent = self.sort {
            query.push(("filters", "IsPlayed".to_owned()));
        }
        query.push(("includeItemTypes", kind.to_owned()));
        query.push(("recursive", "true".to_owned()));
        Ok(("/Items".to_owned(), query))
    }

    /// What to sort by, and the direction of each.
    fn order(&self) -> (&'static str, &'static str) {
        let songs = matches!(self.list, List::Songs);
        match (self.list, self.sort) {
            (List::AlbumSongs, _) => ("ParentIndexNumber,IndexNumber,SortName", "Ascending"),
            (List::ArtistAlbums, _) => ("ProductionYear,SortName", "Ascending"),
            (List::ArtistSongs, _) => {
                ("ProductionYear,Album,ParentIndexNumber,IndexNumber,SortName", "Ascending")
            }
            // The sort name of a song starts with its track number.
            (_, Sort::Name) => (if songs { "Name" } else { "SortName" }, "Ascending"),
            (_, Sort::Artist) if songs => {
                ("AlbumArtist,Album,ParentIndexNumber,IndexNumber,SortName", "Ascending")
            }
            (_, Sort::Artist) => ("AlbumArtist,SortName", "Ascending"),
            // By year first, as not every album has a full release date.
            (_, Sort::Newest) if songs => (
                "ProductionYear,PremiereDate,Album,ParentIndexNumber,IndexNumber,SortName",
                "Descending,Descending,Ascending,Ascending,Ascending,Ascending",
            ),
            (_, Sort::Newest) => ("ProductionYear,PremiereDate,SortName", "Descending,Descending,Ascending"),
            (_, Sort::Added) => ("DateCreated,SortName", "Descending,Ascending"),
            (_, Sort::Played) => ("PlayCount,SortName", "Descending,Ascending"),
            (_, Sort::Recent) => ("DatePlayed,SortName", "Descending,Ascending"),
            (_, Sort::Random) => ("Random", "Ascending"),
        }
    }
}

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new()
        .route("/library", get(list))
        .route("/library/{id}", get(item))
        .route("/genres", get(genres))
        .route("/favorites/{id}", post(favorite))
        .route("/songs/{id}/lyrics", get(lyrics))
        .route("/songs/{id}/similar", get(similar))
}

async fn list(
    State(app): Shared,
    visitor: Visitor,
    Query(listing): Query<Listing>,
) -> Result<Json<Page>, Problem> {
    let session = signed_in(&app, &visitor)?;
    app.jellyfin.page(&session, &listing).await.map(Json)
}

async fn item(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Query(query): Query<Playable>,
) -> Result<Json<LibraryItem>, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    app.jellyfin.item(&session, &id, &query.can).await.map(Json)
}

async fn genres(State(app): Shared, visitor: Visitor) -> Result<Json<Vec<Genre>>, Problem> {
    let session = signed_in(&app, &visitor)?;
    app.jellyfin.genres(&session).await.map(Json)
}

async fn favorite(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Json(wanted): Json<Favorite>,
) -> Result<StatusCode, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    app.jellyfin.set_favorite(&session, &id, wanted.favorite).await?;
    Ok(StatusCode::NO_CONTENT)
}

/// Empty for a song without lyrics.
async fn lyrics(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
) -> Result<Json<Vec<LyricLine>>, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    app.jellyfin.lyrics(&session, &id).await.map(Json)
}

async fn similar(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Query(asked): Query<Similar>,
) -> Result<Json<Vec<LibraryItem>>, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    app.jellyfin.similar(&session, &id, asked.limit.clamp(1, MOST), &asked.can).await.map(Json)
}

#[cfg(test)]
mod tests {
    use super::*;

    const ID: &str = "0123456789abcdef0123456789abcdef";

    fn listing(list: List) -> Listing {
        Listing {
            list,
            of: None,
            start: 0,
            limit: None,
            sort: Sort::Name,
            genre: None,
            decade: None,
            search: None,
            favorites: false,
            before: None,
            can: String::new(),
        }
    }

    fn value<'a>(question: &'a Question, name: &str) -> Option<&'a str> {
        question.1.iter().find(|(n, _)| *n == name).map(|(_, value)| value.as_str())
    }

    #[test]
    fn lists_are_asked_for_in_pages() {
        let asked = Listing { start: 120, limit: Some(9000), ..listing(List::Songs) }.question().unwrap();
        assert_eq!(asked.0, "/Items");
        assert_eq!((value(&asked, "startIndex"), value(&asked, "limit")), (Some("120"), Some("500")));
        assert_eq!(value(&asked, "includeItemTypes"), Some("Audio"));
        assert_eq!(value(&asked, "sortBy"), Some("Name"));
    }

    #[test]
    fn choices_narrow_a_list() {
        let asked = Listing {
            genre: Some(ID.into()),
            search: Some("  sea ".into()),
            favorites: true,
            before: Some('C'),
            sort: Sort::Newest,
            ..listing(List::Albums)
        };
        let asked = asked.question().unwrap();
        assert_eq!((value(&asked, "genreIds"), value(&asked, "searchTerm")), (Some(ID), Some("sea")));
        assert_eq!((value(&asked, "isFavorite"), value(&asked, "nameLessThan")), (Some("true"), Some("C")));
        assert_eq!(value(&asked, "sortOrder"), Some("Descending,Descending,Ascending"));
    }

    #[test]
    fn a_decade_is_ten_years() {
        let asked = Listing { decade: Some(1990), ..listing(List::Albums) }.question().unwrap();
        assert_eq!(value(&asked, "years"), Some("1990,1991,1992,1993,1994,1995,1996,1997,1998,1999"));
        assert_eq!(value(&listing(List::Albums).question().unwrap(), "years"), None);
    }

    #[test]
    fn what_was_never_played_is_not_recent() {
        let asked = Listing { sort: Sort::Recent, ..listing(List::Songs) }.question().unwrap();
        assert_eq!(value(&asked, "sortBy"), Some("DatePlayed,SortName"));
        assert_eq!(value(&asked, "filters"), Some("IsPlayed"));
        let asked = Listing { sort: Sort::Added, ..listing(List::Albums) }.question().unwrap();
        assert_eq!((value(&asked, "sortBy"), value(&asked, "filters")), (Some("DateCreated,SortName"), None));
    }

    #[test]
    fn songs_belong_to_something() {
        let of = |list| Listing { of: Some(ID.into()), ..listing(list) }.question().unwrap();
        assert_eq!(value(&of(List::AlbumSongs), "parentId"), Some(ID));
        assert_eq!(value(&of(List::ArtistAlbums), "albumArtistIds"), Some(ID));
        assert_eq!(of(List::PlaylistSongs).0, format!("/Playlists/{ID}/Items"));
    }

    #[test]
    fn only_item_ids_are_passed_on() {
        assert!(listing(List::AlbumSongs).question().is_err());
        assert!(Listing { of: Some("../x".into()), ..listing(List::PlaylistSongs) }.question().is_err());
        assert!(Listing { genre: Some("Rock".into()), ..listing(List::Albums) }.question().is_err());
    }
}
