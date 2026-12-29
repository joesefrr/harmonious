//! Built-in test sounds, so that the audio page works without a Jellyfin server.
//!
//! "One long chord" is a single sound cut into songs: any gap between them is easy to hear and to
//! measure. "Loud and quiet" is the same chord at different volumes, for volume levelling.

use std::f32::consts::TAU;

use crate::test_api::{Album, Track};

const RATE: usize = 44_100;
const SECONDS: usize = 20;
const SONGS: usize = 3;
const CHORD: [f32; 3] = [220.0, 277.0, 330.0];
/// How far each song of "Loud and quiet" is turned down, in decibels.
const QUIETER: [f32; SONGS] = [0.0, -12.0, -6.0];

pub fn albums() -> Vec<Album> {
    ["chord", "levels"]
        .into_iter()
        .map(|id| Album {
            id: id.to_owned(),
            name: if id == "chord" { "One long chord" } else { "Loud and quiet" }.to_owned(),
            by: "Built-in test sound".to_owned(),
            cover: None,
        })
        .collect()
}

/// None if `album` isn't one of the built-in ones.
pub fn tracks(album: &str) -> Option<Vec<Track>> {
    if album != "chord" && album != "levels" {
        return None;
    }
    Some(
        (0..SONGS)
            .map(|n| Track {
                title: format!("Part {}", n + 1),
                seconds: SECONDS as f64,
                url: format!("/api/test/tone/{album}/{n}"),
                // Brings every part to the level of the quietest.
                track_gain: (album == "levels").then(|| QUIETER[1] - QUIETER[n]),
                album_gain: None,
            })
            .collect(),
    )
}

/// A WAV file, or None if there is no such song.
pub fn wav(album: &str, song: usize) -> Option<Vec<u8>> {
    if song >= SONGS {
        return None;
    }
    let decibels = match album {
        "chord" => 0.0,
        "levels" => QUIETER[song],
        _ => return None,
    };
    let volume = 0.2 * 10f32.powf(decibels / 20.0);
    let count = RATE * SECONDS;
    let mut file = Vec::with_capacity(44 + count * 2);
    header(&mut file, count * 2);
    for i in 0..count {
        // Counted from the start of the album, so that each song carries on exactly from the last.
        // Whole-number frequencies repeat every second, which keeps the sums precise.
        let at = (song * count + i) % RATE;
        let wave: f32 = CHORD.iter().map(|hz| (TAU * hz * at as f32 / RATE as f32).sin()).sum();
        file.extend_from_slice(&((wave * volume * f32::from(i16::MAX)) as i16).to_le_bytes());
    }
    Some(file)
}

/// One channel of 16-bit samples.
fn header(file: &mut Vec<u8>, bytes: usize) {
    let rate = RATE as u32;
    file.extend_from_slice(b"RIFF");
    file.extend_from_slice(&(36 + bytes as u32).to_le_bytes());
    file.extend_from_slice(b"WAVEfmt ");
    file.extend_from_slice(&16u32.to_le_bytes());
    file.extend_from_slice(&1u16.to_le_bytes());
    file.extend_from_slice(&1u16.to_le_bytes());
    file.extend_from_slice(&rate.to_le_bytes());
    file.extend_from_slice(&(rate * 2).to_le_bytes());
    file.extend_from_slice(&2u16.to_le_bytes());
    file.extend_from_slice(&16u16.to_le_bytes());
    file.extend_from_slice(b"data");
    file.extend_from_slice(&(bytes as u32).to_le_bytes());
}

#[cfg(test)]
mod tests {
    use super::*;

    fn samples(album: &str, song: usize) -> Vec<i16> {
        wav(album, song).unwrap()[44..].chunks(2).map(|b| i16::from_le_bytes([b[0], b[1]])).collect()
    }

    #[test]
    fn the_chord_carries_on_into_the_next_song() {
        let (first, second) = (samples("chord", 0), samples("chord", 1));
        let biggest_step = first.windows(2).map(|w| (i32::from(w[1]) - i32::from(w[0])).abs()).max().unwrap();
        let across = (i32::from(second[0]) - i32::from(first[first.len() - 1])).abs();
        assert!(across <= biggest_step, "{across} is a bigger step than {biggest_step}");
    }

    #[test]
    fn levelling_brings_every_part_to_the_same_volume() {
        for (track, quieter) in tracks("levels").unwrap().iter().zip(QUIETER) {
            assert_eq!(track.track_gain.unwrap() + quieter, QUIETER[1]);
        }
    }

    #[test]
    fn unknown_songs_are_refused() {
        assert!(wav("chord", SONGS).is_none());
        assert!(wav("other", 0).is_none());
        assert!(tracks("other").is_none());
    }
}
