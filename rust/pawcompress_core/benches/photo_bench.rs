use criterion::{black_box, criterion_group, criterion_main, Criterion};
use image::{DynamicImage, ImageBuffer, Rgb};
use pawcompress_core::{compress_photo, compress_to_target_size, FORMAT_JPEG, FORMAT_PNG_LOSSY};
use std::io::Cursor;

fn make_synthetic_jpeg(width: u32, height: u32) -> Vec<u8> {
    let img = ImageBuffer::from_fn(width, height, |x, y| {
        let r = ((x * 255) / width.max(1)) as u8;
        let g = ((y * 255) / height.max(1)) as u8;
        let b = (((x ^ y) * 3) & 0xFF) as u8;
        Rgb([r, g, b])
    });
    let dyn_img = DynamicImage::ImageRgb8(img);
    let mut buf = Cursor::new(Vec::new());
    dyn_img.write_to(&mut buf, image::ImageFormat::Jpeg).unwrap();
    buf.into_inner()
}

fn bench_photo_core(c: &mut Criterion) {
    let jpeg_1080p = make_synthetic_jpeg(1920, 1080);

    c.bench_function("compress_photo_jpeg_80pct_q78", |b| {
        b.iter(|| {
            compress_photo(
                black_box(&jpeg_1080p),
                80,
                78,
                FORMAT_JPEG,
                0,
                false,
                false,
            )
            .unwrap()
        })
    });

    c.bench_function("compress_to_target_size_150kb", |b| {
        b.iter(|| {
            compress_to_target_size(
                black_box(&jpeg_1080p),
                150 * 1024,
                FORMAT_JPEG,
                0,
                false,
                false,
            )
            .unwrap()
        })
    });

    c.bench_function("compress_photo_lossy_png_50pct", |b| {
        b.iter(|| {
            compress_photo(
                black_box(&jpeg_1080p),
                50,
                80,
                FORMAT_PNG_LOSSY,
                0,
                false,
                false,
            )
            .unwrap()
        })
    });
}

criterion_group!(benches, bench_photo_core);
criterion_main!(benches);
