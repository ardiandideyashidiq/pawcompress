use fast_image_resize as fr;
use image::codecs::jpeg::JpegEncoder;
use image::{DynamicImage, RgbImage, RgbaImage};
use jni::objects::{JByteArray, JClass};
use jni::sys::{jboolean, jint, jlong};
use jni::JNIEnv;
use std::borrow::Cow;
use std::io::Cursor;

pub const FORMAT_JPEG: i32 = 0;
pub const FORMAT_WEBP: i32 = 1;
pub const FORMAT_PNG_LOSSY: i32 = 2;

pub fn compress_photo(
    input: &[u8],
    scale_percent: i32,
    quality: i32,
    format_code: i32,
    rotation_degrees: i32,
    flip_h: bool,
    flip_v: bool,
) -> Result<Vec<u8>, String> {
    let img = decode_and_transform(input, scale_percent, rotation_degrees, flip_h, flip_v)?;
    let mut out = Vec::with_capacity(input.len().min(512 * 1024));
    encode_image_into(&img, format_code, quality.clamp(5, 100) as u8, &mut out)?;
    Ok(out)
}

pub fn compress_to_target_size(
    input: &[u8],
    target_bytes: usize,
    format_code: i32,
    rotation_degrees: i32,
    flip_h: bool,
    flip_v: bool,
) -> Result<Vec<u8>, String> {
    let target = target_bytes.max(10_240);
    let effective_format = if format_code == FORMAT_WEBP {
        FORMAT_JPEG
    } else {
        format_code
    };

    let base_img = decode_and_transform(input, 100, rotation_degrees, flip_h, flip_v)?;

    let mut scale = 1.0f32;
    let mut scratch = Vec::with_capacity(target.min(512 * 1024));
    let mut best_overall: Option<Vec<u8>> = None;

    for attempt in 0..5 {
        // Borrow base_img on attempt 0 instead of cloning the full decoded image
        let candidate: Cow<'_, DynamicImage> = if attempt == 0 {
            Cow::Borrowed(&base_img)
        } else {
            scale *= 0.78f32;
            let nw = ((base_img.width() as f32) * scale).max(64.0) as u32;
            let nh = ((base_img.height() as f32) * scale).max(64.0) as u32;
            match resize_simd(&base_img, nw, nh) {
                Ok(r) => Cow::Owned(r),
                Err(_) => break,
            }
        };

        // Hoist RGB conversion outside the binary search loop for JPEG
        let rgb_once: Option<Cow<'_, RgbImage>> = if effective_format == FORMAT_JPEG {
            Some(match candidate.as_rgb8() {
                Some(rgb) => Cow::Borrowed(rgb),
                None => Cow::Owned(candidate.to_rgb8()),
            })
        } else {
            None
        };

        let mut low: u8 = 12;
        let mut high: u8 = 95;
        let mut best_for_scale: Option<Vec<u8>> = None;

        while low <= high {
            let mid = low + (high - low) / 2;
            scratch.clear();
            let encode_res = if let Some(rgb) = rgb_once.as_deref() {
                encode_jpeg_into(rgb, mid, &mut scratch)
            } else {
                encode_image_into(&candidate, effective_format, mid, &mut scratch)
            };

            if encode_res.is_ok() {
                if scratch.len() <= target {
                    let close_enough = scratch.len() >= (target * 95) / 100;
                    // Reuse allocation if best_for_scale already exists
                    match best_for_scale.as_mut() {
                        Some(best) => {
                            best.clear();
                            best.extend_from_slice(&scratch);
                        }
                        None => best_for_scale = Some(scratch.clone()),
                    }
                    if close_enough || mid == 100 {
                        break;
                    }
                    low = mid + 1;
                } else {
                    if mid == 0 {
                        break;
                    }
                    high = mid - 1;
                }
            } else {
                break;
            }
        }

        if let Some(found) = best_for_scale {
            best_overall = Some(found);
            break;
        }
    }

    if let Some(best) = best_overall {
        Ok(best)
    } else {
        scratch.clear();
        encode_image_into(&base_img, FORMAT_JPEG, 15, &mut scratch)?;
        Ok(scratch)
    }
}

fn decode_and_transform(
    input: &[u8],
    scale_percent: i32,
    rotation_degrees: i32,
    flip_h: bool,
    flip_v: bool,
) -> Result<DynamicImage, String> {
    let mut img = image::load_from_memory(input).map_err(|e| format!("decode error: {e}"))?;

    img = match rotation_degrees.rem_euclid(360) {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    };

    if flip_h {
        img = img.fliph();
    }
    if flip_v {
        img = img.flipv();
    }

    let clamped_scale = scale_percent.clamp(10, 100) as u32;
    if clamped_scale < 100 {
        let dst_w = ((img.width() * clamped_scale) / 100).max(16);
        let dst_h = ((img.height() * clamped_scale) / 100).max(16);
        img = resize_simd(&img, dst_w, dst_h)?;
    }

    Ok(img)
}

fn resize_simd(img: &DynamicImage, dst_w: u32, dst_h: u32) -> Result<DynamicImage, String> {
    let mut resizer = fr::Resizer::new();
    let options =
        fr::ResizeOptions::new().resize_alg(fr::ResizeAlg::Convolution(fr::FilterType::Lanczos3));

    // Fast path: resize RGB8 directly (U8x3) without converting to RGBA8 (saves 25% bandwidth + 2 copies)
    if let Some(rgb) = img.as_rgb8() {
        let src_image = fr::images::ImageRef::new(
            rgb.width(),
            rgb.height(),
            rgb.as_raw(),
            fr::PixelType::U8x3,
        )
        .map_err(|e| format!("src rgb image error: {e}"))?;
        let mut dst_image = fr::images::Image::new(dst_w, dst_h, fr::PixelType::U8x3);
        resizer
            .resize(&src_image, &mut dst_image, Some(&options))
            .map_err(|e| format!("resize rgb error: {e}"))?;
        let buf = RgbImage::from_raw(dst_w, dst_h, dst_image.into_vec())
            .ok_or_else(|| "failed to construct resized RgbImage".to_string())?;
        return Ok(DynamicImage::ImageRgb8(buf));
    }

    let rgba: Cow<'_, RgbaImage> = match img.as_rgba8() {
        Some(r) => Cow::Borrowed(r),
        None => Cow::Owned(img.to_rgba8()),
    };
    let src_image = fr::images::ImageRef::new(
        rgba.width(),
        rgba.height(),
        rgba.as_raw(),
        fr::PixelType::U8x4,
    )
    .map_err(|e| format!("src rgba image error: {e}"))?;
    let mut dst_image = fr::images::Image::new(dst_w, dst_h, fr::PixelType::U8x4);
    resizer
        .resize(&src_image, &mut dst_image, Some(&options))
        .map_err(|e| format!("resize rgba error: {e}"))?;

    let buf = RgbaImage::from_raw(dst_w, dst_h, dst_image.into_vec())
        .ok_or_else(|| "failed to construct resized RgbaImage".to_string())?;
    Ok(DynamicImage::ImageRgba8(buf))
}

fn encode_jpeg_into(rgb: &RgbImage, quality: u8, out: &mut Vec<u8>) -> Result<(), String> {
    let mut encoder = JpegEncoder::new_with_quality(out, quality.clamp(5, 100));
    encoder
        .encode_image(rgb)
        .map_err(|e| format!("jpeg encode error: {e}"))
}

fn encode_image_into(
    img: &DynamicImage,
    format_code: i32,
    quality: u8,
    out: &mut Vec<u8>,
) -> Result<(), String> {
    match format_code {
        FORMAT_PNG_LOSSY => encode_lossy_png_into(img, quality, out),
        FORMAT_WEBP => {
            let mut cursor = Cursor::new(out);
            img.write_to(&mut cursor, image::ImageFormat::WebP)
                .map_err(|e| format!("webp encode error: {e}"))
        }
        _ => match img.as_rgb8() {
            Some(rgb) => encode_jpeg_into(rgb, quality, out),
            None => {
                let rgb = img.to_rgb8();
                encode_jpeg_into(&rgb, quality, out)
            }
        },
    }
}

fn encode_lossy_png_into(img: &DynamicImage, quality: u8, out: &mut Vec<u8>) -> Result<(), String> {
    let rgba: Cow<'_, RgbaImage> = match img.as_rgba8() {
        Some(r) => Cow::Borrowed(r),
        None => Cow::Owned(img.to_rgba8()),
    };
    let width = rgba.width() as usize;
    let height = rgba.height() as usize;

    let mut pixels = Vec::with_capacity(width * height);
    pixels.extend(
        rgba.as_raw()
            .as_chunks::<4>()
            .0
            .iter()
            .map(|c| imagequant::RGBA::new(c[0], c[1], c[2], c[3])),
    );

    let mut liq = imagequant::new();
    let max_q = quality.clamp(20, 100);
    // min_q = 0 ensures quantization always succeeds even on high-entropy images
    liq.set_quality(0, max_q)
        .map_err(|e| format!("liq quality error: {e}"))?;
    liq.set_speed(4)
        .map_err(|e| format!("liq speed error: {e}"))?;

    let mut liq_img = liq
        .new_image(pixels, width, height, 0.0)
        .map_err(|e| format!("liq image error: {e}"))?;
    let mut quantized = liq
        .quantize(&mut liq_img)
        .map_err(|e| format!("liq quantize error: {e}"))?;
    quantized
        .set_dithering_level(0.8)
        .map_err(|e| format!("liq dither error: {e}"))?;

    let (palette, indexed_pixels) = quantized
        .remapped(&mut liq_img)
        .map_err(|e| format!("liq remap error: {e}"))?;

    let mut encoder = png::Encoder::new(out, width as u32, height as u32);
    encoder.set_color(png::ColorType::Indexed);
    encoder.set_depth(png::BitDepth::Eight);
    encoder.set_compression(png::Compression::Fast);

    let mut rgb_palette = Vec::with_capacity(palette.len() * 3);
    for c in &palette {
        rgb_palette.push(c.r);
        rgb_palette.push(c.g);
        rgb_palette.push(c.b);
    }
    encoder.set_palette(rgb_palette);

    if palette.iter().any(|c| c.a < 255) {
        let mut trns = Vec::with_capacity(palette.len());
        for c in &palette {
            trns.push(c.a);
        }
        encoder.set_trns(trns);
    }

    let mut writer = encoder
        .write_header()
        .map_err(|e| format!("png header error: {e}"))?;
    writer
        .write_image_data(&indexed_pixels)
        .map_err(|e| format!("png write error: {e}"))?;

    Ok(())
}

#[no_mangle]
pub extern "system" fn Java_com_rdndds_pawcompress_engine_photo_RustPhotoBridge_nativeCompressPhoto<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JByteArray<'local>,
    scale_percent: jint,
    quality: jint,
    format_code: jint,
    rotation_degrees: jint,
    flip_h: jboolean,
    flip_v: jboolean,
) -> JByteArray<'local> {
    let bytes = match env.convert_byte_array(&input) {
        Ok(b) => b,
        Err(_) => return env.new_byte_array(0).unwrap(),
    };

    match compress_photo(
        &bytes,
        scale_percent,
        quality,
        format_code,
        rotation_degrees,
        flip_h != 0,
        flip_v != 0,
    ) {
        Ok(encoded) => env
            .byte_array_from_slice(&encoded)
            .unwrap_or_else(|_| env.new_byte_array(0).unwrap()),
        Err(_) => env.new_byte_array(0).unwrap(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rdndds_pawcompress_engine_photo_RustPhotoBridge_nativeCompressToTargetSize<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JByteArray<'local>,
    target_bytes: jlong,
    format_code: jint,
    rotation_degrees: jint,
    flip_h: jboolean,
    flip_v: jboolean,
) -> JByteArray<'local> {
    let bytes = match env.convert_byte_array(&input) {
        Ok(b) => b,
        Err(_) => return env.new_byte_array(0).unwrap(),
    };

    match compress_to_target_size(
        &bytes,
        target_bytes.max(0) as usize,
        format_code,
        rotation_degrees,
        flip_h != 0,
        flip_v != 0,
    ) {
        Ok(encoded) => env
            .byte_array_from_slice(&encoded)
            .unwrap_or_else(|_| env.new_byte_array(0).unwrap()),
        Err(_) => env.new_byte_array(0).unwrap(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::{ImageBuffer, Rgb};

    fn sample_jpeg(w: u32, h: u32) -> Vec<u8> {
        let img = ImageBuffer::from_fn(w, h, |x, y| {
            Rgb([
                ((x * 255) / w.max(1)) as u8,
                ((y * 255) / h.max(1)) as u8,
                ((x + y) & 0xFF) as u8,
            ])
        });
        let mut out = Vec::new();
        JpegEncoder::new_with_quality(&mut out, 95)
            .encode_image(&img)
            .unwrap();
        out
    }

    #[test]
    fn jpeg_resize_and_compress_succeeds() {
        let src = sample_jpeg(640, 480);
        let out = compress_photo(&src, 50, 75, FORMAT_JPEG, 0, false, false).unwrap();
        assert!(!out.is_empty());
        assert!(out.len() < src.len());
    }

    #[test]
    fn lossy_png_succeeds() {
        let src = sample_jpeg(320, 240);
        let out = compress_photo(&src, 100, 80, FORMAT_PNG_LOSSY, 0, false, false).unwrap();
        assert!(!out.is_empty());
    }

    #[test]
    fn target_size_solver_respects_budget() {
        let src = sample_jpeg(800, 600);
        let target = 25 * 1024;
        let out = compress_to_target_size(&src, target, FORMAT_JPEG, 0, false, false).unwrap();
        assert!(!out.is_empty());
        assert!(out.len() <= target);
    }
}
