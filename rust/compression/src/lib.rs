//! Compact encoding for integer time-series (for example daily step or water-minute series).
//! Delta + zigzag + LEB128 varints need no external dependencies and shrink monotonic logs.

pub fn delta_encode(values: &[i64]) -> Vec<i64> {
    let mut out = Vec::with_capacity(values.len());
    let mut previous = 0i64;
    for &value in values {
        out.push(value.wrapping_sub(previous));
        previous = value;
    }
    out
}

pub fn delta_decode(deltas: &[i64]) -> Vec<i64> {
    let mut out = Vec::with_capacity(deltas.len());
    let mut current = 0i64;
    for &delta in deltas {
        current = current.wrapping_add(delta);
        out.push(current);
    }
    out
}

pub fn zigzag_encode(value: i64) -> u64 {
    ((value << 1) ^ (value >> 63)) as u64
}

pub fn zigzag_decode(value: u64) -> i64 {
    ((value >> 1) as i64) ^ (-((value & 1) as i64))
}

pub fn encode_varints(values: &[u64]) -> Vec<u8> {
    let mut out = Vec::with_capacity(values.len());
    for &value in values {
        let mut v = value;
        loop {
            let mut byte = (v & 0x7f) as u8;
            v >>= 7;
            if v != 0 {
                byte |= 0x80;
            }
            out.push(byte);
            if v == 0 {
                break;
            }
        }
    }
    out
}

/// Returns `None` for truncated or overlong (>10 byte) input.
pub fn decode_varints(bytes: &[u8]) -> Option<Vec<u64>> {
    let mut out = Vec::new();
    let mut value: u64 = 0;
    let mut shift: u32 = 0;
    for &byte in bytes {
        value |= ((byte & 0x7f) as u64).checked_shl(shift)?;
        if byte & 0x80 == 0 {
            out.push(value);
            value = 0;
            shift = 0;
        } else {
            shift += 7;
            if shift >= 64 {
                return None;
            }
        }
    }
    if shift != 0 {
        return None;
    }
    Some(out)
}

/// Encode a series using delta + zigzag + varint.
pub fn compact_series(values: &[i64]) -> Vec<u8> {
    let encoded: Vec<u64> = delta_encode(values).into_iter().map(zigzag_encode).collect();
    encode_varints(&encoded)
}

/// Decode bytes produced by [`compact_series`].
pub fn expand_series(bytes: &[u8]) -> Option<Vec<i64>> {
    let varints = decode_varints(bytes)?;
    let deltas: Vec<i64> = varints.into_iter().map(zigzag_decode).collect();
    Some(delta_decode(&deltas))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn delta_round_trip() {
        let values = vec![0, 5, 9, 30, 31, 2, -4, -4, 1000];
        assert_eq!(delta_decode(&delta_encode(&values)), values);
    }

    #[test]
    fn varint_round_trip() {
        let values = vec![0u64, 1, 127, 128, 300, 16_384, u32::MAX as u64, i64::MAX as u64];
        let bytes = encode_varints(&values);
        assert_eq!(decode_varints(&bytes), Some(values));
    }

    #[test]
    fn compact_series_is_compact_and_lossless() {
        // A monotonically rising minute-of-day series compresses well.
        let series: Vec<i64> = (0..=60).map(|minute| 6 * 60 + minute).collect();
        let encoded = compact_series(&series);
        assert!(encoded.len() < 90, "expected small encoding, got {} bytes", encoded.len());
        assert_eq!(expand_series(&encoded), Some(series));
    }

    #[test]
    fn zigzag_maps_small_signed_values() {
        assert_eq!(zigzag_encode(0), 0);
        assert_eq!(zigzag_encode(-1), 1);
        assert_eq!(zigzag_encode(1), 2);
        assert_eq!(zigzag_encode(-2), 3);
        for value in [-1_000_000i64, -1, 0, 1, 1_000_000, i64::MIN, i64::MAX] {
            assert_eq!(zigzag_decode(zigzag_encode(value)), value);
        }
    }

    #[test]
    fn truncated_input_is_rejected() {
        assert_eq!(compact_series(&[300]), vec![0xd8, 0x04]);
        assert_eq!(expand_series(&[0xd8]), None);
        assert_eq!(expand_series(&[0x80; 11]), None);
    }
}
