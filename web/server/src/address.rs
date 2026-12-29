//! Turns what someone typed into the addresses worth trying. Ported from ServerAddress.kt.

/// Oldest server with the lyrics and track gain data Harmonious relies on.
pub const MINIMUM_VERSION: &str = "10.9";

/// The addresses to try for `input`, best first; none if it can't be an address.
pub fn candidates(input: &str) -> Vec<String> {
    let text = input.trim();
    // Unlike the TV app, refuse "?" and "#": with them, a visitor could make this server ask for any
    // page on its network, not just the one that says whether Jellyfin is there.
    if text.contains(|c: char| c.is_whitespace() || c == '?' || c == '#') {
        return Vec::new();
    }
    if let Some((scheme, rest)) = text.split_once("://") {
        let (scheme, rest) = (scheme.to_lowercase(), rest.trim_end_matches('/'));
        let usable = (scheme == "http" || scheme == "https") && !rest.is_empty();
        return if usable { vec![format!("{scheme}://{rest}")] } else { Vec::new() };
    }

    let text = text.trim_end_matches('/');
    if text.is_empty() {
        return Vec::new();
    }
    let (host, path) = text.split_at(text.find('/').unwrap_or(text.len()));
    let mut found = vec![format!("https://{text}"), format!("http://{text}")];
    if !has_port(host) {
        // 8096 is Jellyfin's default port.
        found.push(format!("http://{host}:8096{path}"));
    }
    found
}

fn has_port(host: &str) -> bool {
    host.rsplit_once(':')
        .is_some_and(|(_, port)| !port.is_empty() && port.bytes().all(|b| b.is_ascii_digit()))
}

pub fn is_supported_version(version: &str) -> bool {
    let parts: Option<Vec<u32>> = version.split('.').map(|part| part.parse().ok()).collect();
    matches!(parts.as_deref(), Some([major, minor, ..]) if (*major, *minor) >= (10, 9))
}

/// Whether an address means the machine it is used on. In a container, that is the container.
pub fn points_at_itself(address: &str) -> bool {
    let host = address.trim().split_once("://").map_or(address.trim(), |(_, rest)| rest);
    ["localhost", "127.", "[::1]"].iter().any(|start| host.starts_with(start))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bare_host_tries_https_http_then_default_port() {
        assert_eq!(
            candidates(" nas.local/ "),
            ["https://nas.local", "http://nas.local", "http://nas.local:8096"]
        );
    }

    #[test]
    fn given_port_and_path_are_kept() {
        assert_eq!(candidates("10.0.0.2:8920/jf"), ["https://10.0.0.2:8920/jf", "http://10.0.0.2:8920/jf"]);
    }

    #[test]
    fn given_scheme_is_respected() {
        assert_eq!(candidates("HTTP://nas:8096/"), ["http://nas:8096"]);
    }

    #[test]
    fn rejects_what_is_not_an_address() {
        for input in ["", "my server", "ftp://nas", "http://", "nas/page?x=", "nas/page#x"] {
            assert!(candidates(input).is_empty(), "{input}");
        }
    }

    #[test]
    fn requires_jellyfin_10_9() {
        for version in ["10.9.0", "10.11.3", "12.0"] {
            assert!(is_supported_version(version), "{version}");
        }
        for version in ["10.8.13", "", "garbage", "11"] {
            assert!(!is_supported_version(version), "{version}");
        }
    }

    #[test]
    fn spots_addresses_that_mean_the_container() {
        assert!(points_at_itself("http://localhost:8096"));
        assert!(points_at_itself("127.0.0.1:8096"));
        assert!(!points_at_itself("http://192.168.1.20:8096"));
        assert!(!points_at_itself("http://jellyfin:8096"));
    }
}
