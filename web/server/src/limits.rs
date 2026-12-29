//! Slows down guessing, by counting what each address does.

use std::{
    collections::HashMap,
    net::IpAddr,
    sync::{Mutex, MutexGuard, PoisonError},
    time::{Duration, Instant},
};

use axum::http::StatusCode;

use crate::problem::Problem;

/// Allows `most` tries from one address in each stretch of `window`.
pub struct Limiter {
    most: u32,
    window: Duration,
    seen: Mutex<HashMap<IpAddr, (Instant, u32)>>,
}

impl Limiter {
    pub fn new(most: u32, window: Duration) -> Self {
        Self { most, window, seen: Mutex::default() }
    }

    /// Counts a try, or refuses it. Counted before it is made, so that many at once don't slip by.
    pub fn take(&self, visitor: IpAddr) -> Result<(), Problem> {
        let now = Instant::now();
        let mut seen = self.seen();
        seen.retain(|_, (since, _)| now.duration_since(*since) < self.window);
        let (_, count) = seen.entry(whose(visitor)).or_insert((now, 0));
        if *count >= self.most {
            return Err(Problem::new(
                StatusCode::TOO_MANY_REQUESTS,
                "Too many attempts. Wait a few minutes, then try again.",
            ));
        }
        *count += 1;
        Ok(())
    }

    /// Takes back one try, for when it turned out fine.
    pub fn give_back(&self, visitor: IpAddr) {
        if let Some((_, count)) = self.seen().get_mut(&whose(visitor)) {
            *count = count.saturating_sub(1);
        }
    }

    fn seen(&self) -> MutexGuard<'_, HashMap<IpAddr, (Instant, u32)>> {
        self.seen.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

/// One home usually has a whole /64 of IPv6 addresses, so those count as one.
fn whose(visitor: IpAddr) -> IpAddr {
    match visitor {
        IpAddr::V4(_) => visitor,
        IpAddr::V6(v6) => IpAddr::V6((v6.to_bits() >> 64 << 64).into()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn each_address_has_its_own_count() {
        let limiter = Limiter::new(2, Duration::from_secs(60));
        let (a, b) = ("10.0.0.1".parse().unwrap(), "10.0.0.2".parse().unwrap());
        assert!(limiter.take(a).is_ok() && limiter.take(a).is_ok());
        assert!(limiter.take(a).is_err());
        assert!(limiter.take(b).is_ok());
        limiter.give_back(a);
        assert!(limiter.take(a).is_ok());
    }

    #[test]
    fn neighbouring_ipv6_addresses_count_together() {
        let limiter = Limiter::new(1, Duration::from_secs(60));
        assert!(limiter.take("2001:db8::1".parse().unwrap()).is_ok());
        assert!(limiter.take("2001:db8::ffff:2".parse().unwrap()).is_err());
        assert!(limiter.take("2001:db8:0:1::1".parse().unwrap()).is_ok());
    }

    #[test]
    fn the_count_starts_again_after_a_while() {
        let limiter = Limiter::new(1, Duration::ZERO);
        let visitor = "10.0.0.1".parse().unwrap();
        assert!(limiter.take(visitor).is_ok() && limiter.take(visitor).is_ok());
    }
}
