//! Which songs a browser can play as they are. Everything else is converted by Jellyfin.

/// Whether `can` covers a song. `can` is what the browser reported: pairs such as
/// "flac/flac,mp4/aac". `container` may hold several names, as Jellyfin's do ("mov,mp4,m4a").
/// Anything unknown is converted, which plays everywhere.
pub fn plays_as_is(container: Option<&str>, codec: Option<&str>, can: &str) -> bool {
    let (Some(container), Some(codec)) = (container, codec.and_then(codec_family)) else { return false };
    container.split(',').filter_map(container_family).any(|container| {
        can.split(',').filter_map(|pair| pair.split_once('/')).any(|pair| pair == (container, codec))
    })
}

fn container_family(name: &str) -> Option<&'static str> {
    Some(match name.trim().to_ascii_lowercase().as_str() {
        "mp3" => "mp3",
        "aac" => "aac",
        "mp4" | "m4a" | "m4b" | "mov" => "mp4",
        "flac" => "flac",
        "ogg" | "oga" | "opus" => "ogg",
        "webm" | "webma" => "webm",
        "wav" => "wav",
        _ => return None,
    })
}

fn codec_family(name: &str) -> Option<&'static str> {
    Some(match name.trim().to_ascii_lowercase().as_str() {
        "mp3" => "mp3",
        "aac" => "aac",
        "alac" => "alac",
        "flac" => "flac",
        "opus" => "opus",
        "vorbis" => "vorbis",
        "pcm_u8" | "pcm_s16le" | "pcm_s24le" | "pcm_f32le" => "pcm",
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    const CAN: &str = "mp3/mp3,mp4/aac,flac/flac,ogg/opus,wav/pcm";

    #[test]
    fn common_formats_play_as_they_are() {
        assert!(plays_as_is(Some("flac"), Some("flac"), CAN));
        assert!(plays_as_is(Some("mp3"), Some("MP3"), CAN));
        assert!(plays_as_is(Some("mov,mp4,m4a"), Some("aac"), CAN));
        assert!(plays_as_is(Some("wav"), Some("pcm_s16le"), CAN));
    }

    #[test]
    fn unsupported_or_unknown_formats_are_converted() {
        assert!(!plays_as_is(Some("asf"), Some("wmav2"), CAN));
        assert!(!plays_as_is(Some("dsf"), Some("dsd_lsbf"), CAN));
        assert!(!plays_as_is(Some("ape"), Some("flac"), CAN));
        assert!(!plays_as_is(Some("flac"), None, CAN));
        assert!(!plays_as_is(None, Some("flac"), CAN));
        assert!(!plays_as_is(Some("flac"), Some("flac"), ""));
    }

    #[test]
    fn what_plays_depends_on_the_browser() {
        assert!(!plays_as_is(Some("m4a"), Some("alac"), CAN));
        assert!(plays_as_is(Some("m4a"), Some("alac"), "mp4/aac,mp4/alac"));
        // The right codec in the wrong container is no use.
        assert!(!plays_as_is(Some("webm"), Some("opus"), CAN));
    }
}
