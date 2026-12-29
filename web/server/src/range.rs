//! HTTP range requests, which browsers use to seek. Safari won't play sound without them.

use axum::{
    http::{HeaderMap, StatusCode, header},
    response::{IntoResponse, Response},
};

#[derive(Debug, PartialEq)]
enum Part {
    All,
    /// The first and last byte wanted, both included.
    Bytes(usize, usize),
    Impossible,
}

/// Answers with all of `data`, or the part of it that was asked for.
pub fn respond(headers: &HeaderMap, content_type: &'static str, data: Vec<u8>) -> Response {
    let asked = headers.get(header::RANGE).and_then(|v| v.to_str().ok());
    let common = [(header::CONTENT_TYPE, content_type), (header::ACCEPT_RANGES, "bytes")];
    let total = data.len();
    match parse(asked, total) {
        Part::All => (common, data).into_response(),
        Part::Bytes(first, last) => (
            StatusCode::PARTIAL_CONTENT,
            common,
            [(header::CONTENT_RANGE, format!("bytes {first}-{last}/{total}"))],
            data[first..=last].to_vec(),
        )
            .into_response(),
        Part::Impossible => {
            (StatusCode::RANGE_NOT_SATISFIABLE, [(header::CONTENT_RANGE, format!("bytes */{total}"))])
                .into_response()
        }
    }
}

/// Anything not understood, including several ranges at once, may be answered with everything.
fn parse(asked: Option<&str>, total: usize) -> Part {
    let Some((from, to)) = asked.and_then(|v| v.strip_prefix("bytes=")).and_then(|v| v.split_once('-'))
    else {
        return Part::All;
    };
    let (first, last) = match (from.trim().parse::<usize>(), to.trim().parse::<usize>()) {
        (Ok(first), Ok(last)) if first <= last => (first, last.min(total.saturating_sub(1))),
        (Ok(first), Err(_)) if to.trim().is_empty() => (first, total.saturating_sub(1)),
        // "-500" means the last 500 bytes.
        (Err(_), Ok(count)) if from.trim().is_empty() => {
            if count == 0 {
                return Part::Impossible;
            }
            (total.saturating_sub(count), total.saturating_sub(1))
        }
        _ => return Part::All,
    };
    if first < total { Part::Bytes(first, last) } else { Part::Impossible }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_the_forms_browsers_send() {
        assert_eq!(parse(None, 100), Part::All);
        assert_eq!(parse(Some("bytes=0-1"), 100), Part::Bytes(0, 1));
        assert_eq!(parse(Some("bytes=40-"), 100), Part::Bytes(40, 99));
        assert_eq!(parse(Some("bytes=-10"), 100), Part::Bytes(90, 99));
        assert_eq!(parse(Some("bytes=40-900"), 100), Part::Bytes(40, 99));
    }

    #[test]
    fn refuses_what_is_past_the_end() {
        assert_eq!(parse(Some("bytes=100-"), 100), Part::Impossible);
        assert_eq!(parse(Some("bytes=-0"), 100), Part::Impossible);
        assert_eq!(parse(Some("bytes=0-"), 0), Part::Impossible);
    }

    #[test]
    fn sends_everything_when_unsure() {
        assert_eq!(parse(Some("bytes=0-1,5-6"), 100), Part::All);
        assert_eq!(parse(Some("bytes=9-3"), 100), Part::All);
        assert_eq!(parse(Some("lines=0-1"), 100), Part::All);
    }
}
