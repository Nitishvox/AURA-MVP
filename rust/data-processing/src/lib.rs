//! Pure data-processing helpers for nutrition, hydration and weekly activity trends.

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Nutrition {
    pub calories: f64,
    pub protein_g: f64,
    pub carbs_g: f64,
    pub fat_g: f64,
    pub fibre_g: f64,
}

/// Scale one serving by a quantity and round to one decimal place.
/// Callers must still label the result as an estimate.
pub fn scale_nutrition(per_serving: Nutrition, quantity: f64) -> Nutrition {
    let q = if quantity.is_finite() && quantity > 0.0 { quantity } else { 0.0 };
    let r = |v: f64| (v * q * 10.0).round() / 10.0;
    Nutrition {
        calories: r(per_serving.calories),
        protein_g: r(per_serving.protein_g),
        carbs_g: r(per_serving.carbs_g),
        fat_g: r(per_serving.fat_g),
        fibre_g: r(per_serving.fibre_g),
    }
}

pub fn hydration_percent(total_ml: f64, goal_ml: f64) -> f64 {
    if !goal_ml.is_finite() || goal_ml <= 0.0 || !total_ml.is_finite() || total_ml <= 0.0 {
        return 0.0;
    }
    ((total_ml / goal_ml * 1000.0).round() / 10.0).clamp(0.0, 100.0)
}

/// Progress toward the WHO general adult target of 150 minutes per week.
/// This is general guidance, not a personal medical target.
pub fn weekly_activity_percent(daily_minutes: &[u32; 7]) -> f64 {
    let total: u32 = daily_minutes.iter().sum();
    ((total as f64 / 150.0 * 1000.0).round() / 10.0).clamp(0.0, 100.0)
}

pub fn moving_average(values: &[f64], window: usize) -> Vec<f64> {
    if window == 0 || values.is_empty() {
        return Vec::new();
    }
    let mut out = Vec::with_capacity(values.len());
    let mut sum = 0.0;
    for (index, &value) in values.iter().enumerate() {
        sum += value;
        if index >= window {
            sum -= values[index - window];
        }
        let count = (index + 1).min(window) as f64;
        out.push(((sum / count) * 100.0).round() / 100.0);
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn idli() -> Nutrition {
        Nutrition { calories: 39.0, protein_g: 2.0, carbs_g: 8.0, fat_g: 0.2, fibre_g: 0.4 }
    }

    #[test]
    fn scales_food_servings() {
        let two = scale_nutrition(idli(), 2.0);
        assert_eq!(two.calories, 78.0);
        assert_eq!(two.protein_g, 4.0);
        assert_eq!(two.carbs_g, 16.0);
        assert_eq!(two.fat_g, 0.4);
        assert_eq!(two.fibre_g, 0.8);
    }

    #[test]
    fn invalid_quantity_is_zero_not_nan() {
        assert_eq!(scale_nutrition(idli(), -3.0).calories, 0.0);
        assert_eq!(scale_nutrition(idli(), f64::NAN).protein_g, 0.0);
    }

    #[test]
    fn hydration_respects_goal_clamp() {
        assert_eq!(hydration_percent(500.0, 2000.0), 25.0);
        assert_eq!(hydration_percent(2500.0, 2000.0), 100.0);
        assert_eq!(hydration_percent(500.0, 0.0), 0.0);
    }

    #[test]
    fn weekly_activity_uses_150_minute_reference() {
        assert_eq!(weekly_activity_percent(&[30, 30, 0, 30, 0, 30, 30]), 100.0);
        assert_eq!(weekly_activity_percent(&[15, 0, 0, 0, 0, 0, 0]), 10.0);
        assert_eq!(weekly_activity_percent(&[0; 7]), 0.0);
    }

    #[test]
    fn moving_average_is_bounded_and_ordered() {
        let values = [10.0, 20.0, 30.0, 40.0, 50.0];
        assert_eq!(moving_average(&values, 3), vec![10.0, 15.0, 20.0, 30.0, 40.0]);
        assert!(moving_average(&values, 0).is_empty());
    }
}
