//! Shared AURA scoring primitives used by native helpers and tests.
//! The same transparent weights are returned by the backend daily summary.

pub const APP_NAME: &str = "AURA";
pub const SCORE_NOTE: &str =
    "Balance score is based only on what you logged. Missing logs are not proof of inactivity.";

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ScoreComponents {
    pub hydration: f64,
    pub nutrition: f64,
    pub activity: f64,
    pub sleep: f64,
    pub learning: f64,
}

pub fn clamp_score(value: f64) -> f64 {
    if value.is_nan() {
        return 0.0;
    }
    value.clamp(0.0, 100.0)
}

fn round1(value: f64) -> f64 {
    (value * 10.0).round() / 10.0
}

/// Weighted balance score: hydration 20%, nutrition 25%, activity 20%, sleep 25%, learning 10%.
pub fn balance_score(components: ScoreComponents) -> f64 {
    round1(
        0.20 * clamp_score(components.hydration)
            + 0.25 * clamp_score(components.nutrition)
            + 0.20 * clamp_score(components.activity)
            + 0.25 * clamp_score(components.sleep)
            + 0.10 * clamp_score(components.learning),
    )
}

pub fn score_label(score: f64) -> &'static str {
    let s = clamp_score(score);
    if s >= 85.0 {
        "Great"
    } else if s >= 65.0 {
        "Good"
    } else if s >= 40.0 {
        "Building"
    } else if s > 0.0 {
        "Starting"
    } else {
        "No data yet"
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn weights_match_specification() {
        let score = balance_score(ScoreComponents {
            hydration: 100.0, nutrition: 100.0, activity: 100.0, sleep: 100.0, learning: 100.0,
        });
        assert_eq!(score, 100.0);
        let partial = balance_score(ScoreComponents {
            hydration: 50.0, nutrition: 100.0, activity: 0.0, sleep: 80.0, learning: 40.0,
        });
        // 10 + 25 + 0 + 20 + 4 = 59
        assert_eq!(partial, 59.0);
    }

    #[test]
    fn empty_day_is_zero_and_not_negative() {
        let zero = balance_score(ScoreComponents {
            hydration: 0.0, nutrition: 0.0, activity: 0.0, sleep: 0.0, learning: 0.0,
        });
        assert_eq!(zero, 0.0);
        assert_eq!(score_label(zero), "No data yet");
        assert_eq!(clamp_score(-10.0), 0.0);
        assert_eq!(clamp_score(250.0), 100.0);
    }
}
