//! Storage budget accounting for the 200 MB local-data target.
//! Limits are measured in bytes (1 MB = 1,048,576 bytes) and enforced per category.

pub const MB: u64 = 1024 * 1024;
pub const TOTAL_BUDGET_BYTES: u64 = 200 * MB;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Category {
    ApkAndNative,
    Database,
    VoiceCache,
    FoodImageCache,
    OtherMedia,
    LogsAndTemp,
    Reserved,
}

impl Category {
    pub const ALL: [Category; 7] = [
        Category::ApkAndNative, Category::Database, Category::VoiceCache, Category::FoodImageCache,
        Category::OtherMedia, Category::LogsAndTemp, Category::Reserved,
    ];

    pub fn budget_bytes(self) -> u64 {
        match self {
            Category::ApkAndNative => 40 * MB,
            Category::Database => 30 * MB,
            Category::VoiceCache => 20 * MB,
            Category::FoodImageCache => 30 * MB,
            Category::OtherMedia => 20 * MB,
            Category::LogsAndTemp => 10 * MB,
            Category::Reserved => 50 * MB,
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct StorageUsage {
    pub apk_and_native: u64,
    pub database: u64,
    pub voice_cache: u64,
    pub food_image_cache: u64,
    pub other_media: u64,
    pub logs_and_temp: u64,
}

impl StorageUsage {
    pub fn used(&self, category: Category) -> u64 {
        match category {
            Category::ApkAndNative => self.apk_and_native,
            Category::Database => self.database,
            Category::VoiceCache => self.voice_cache,
            Category::FoodImageCache => self.food_image_cache,
            Category::OtherMedia => self.other_media,
            Category::LogsAndTemp => self.logs_and_temp,
            Category::Reserved => 0,
        }
    }

    pub fn total(&self) -> u64 {
        Category::ALL.iter().map(|c| self.used(*c)).sum()
    }

    pub fn within_budget(&self) -> bool {
        self.total() <= TOTAL_BUDGET_BYTES && self.over_budget_categories().is_empty()
    }

    pub fn remaining(&self) -> u64 {
        TOTAL_BUDGET_BYTES.saturating_sub(self.total())
    }

    pub fn over_budget_categories(&self) -> Vec<Category> {
        Category::ALL
            .into_iter()
            .filter(|category| self.used(*category) > category.budget_bytes())
            .collect()
    }

    pub fn is_low_storage(&self) -> bool {
        self.remaining() < 20 * MB || self.within_budget() == false
    }
}

pub fn format_bytes(bytes: u64) -> String {
    if bytes >= MB {
        format!("{:.1} MB", bytes as f64 / MB as f64)
    } else if bytes >= 1024 {
        format!("{:.1} KB", bytes as f64 / 1024.0)
    } else {
        format!("{} B", bytes)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn category_budgets_sum_to_200_mb() {
        let total: u64 = Category::ALL.iter().map(|c| c.budget_bytes()).sum();
        assert_eq!(total, 200 * MB);
        assert_eq!(TOTAL_BUDGET_BYTES, total);
    }

    #[test]
    fn empty_usage_is_within_budget() {
        let usage = StorageUsage::default();
        assert!(usage.within_budget());
        assert_eq!(usage.remaining(), 200 * MB);
        assert!(!usage.is_low_storage());
    }

    #[test]
    fn over_budget_category_is_detected_even_when_total_is_small() {
        let usage = StorageUsage { voice_cache: 21 * MB, ..Default::default() };
        assert!(!usage.within_budget());
        assert_eq!(usage.over_budget_categories(), vec![Category::VoiceCache]);
    }

    #[test]
    fn total_over_200_mb_is_detected() {
        let usage = StorageUsage {
            apk_and_native: 40 * MB, database: 30 * MB, voice_cache: 20 * MB,
            food_image_cache: 30 * MB, other_media: 20 * MB, logs_and_temp: 10 * MB,
        };
        assert!(usage.within_budget());
        assert_eq!(usage.remaining(), 50 * MB);
        let over = StorageUsage { other_media: 21 * MB, ..usage };
        assert!(!over.within_budget());
        assert_eq!(over.remaining(), 49 * MB);
        assert!(over.is_low_storage());
    }

    #[test]
    fn formats_sizes() {
        assert_eq!(format_bytes(512), "512 B");
        assert_eq!(format_bytes(1536), "1.5 KB");
        assert_eq!(format_bytes(200 * MB), "200.0 MB");
    }
}
