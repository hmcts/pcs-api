import { createRequire } from 'node:module';
import path from 'node:path';
import { createCanvas } from '@napi-rs/canvas';
import { PDFDocument } from 'pdf-lib';
import { getDocument } from 'pdfjs-dist/legacy/build/pdf.mjs';
import sharp from 'sharp';

const pdfjsRoot = path.dirname(createRequire(import.meta.url).resolve('pdfjs-dist/package.json'));
const assets = {
  wasmUrl: `${pdfjsRoot}/wasm/`,
  standardFontDataUrl: `${pdfjsRoot}/standard_fonts/`,
  cMapUrl: `${pdfjsRoot}/cmaps/`,
  cMapPacked: true,
  iccUrl: `${pdfjsRoot}/iccs/`,
  verbosity: 0,
};

const A4 = [595.28, 841.89];

// Renders one page and degrades it the way a flatbed or sheet-fed scanner does: skew, offset, uneven lighting,
// sensor noise and dust. Returns a greyscale JPEG.
async function scanPage(pdfPage, { dpi, rng, quality }) {
  const scale = dpi / 72;
  const width = Math.round(A4[0] * scale);
  const height = Math.round(A4[1] * scale);
  const vp = pdfPage.getViewport({ scale: width / pdfPage.getViewport({ scale: 1 }).width });

  const flat = createCanvas(width, height);
  const fctx = flat.getContext('2d');
  fctx.fillStyle = '#fff';
  fctx.fillRect(0, 0, width, height);
  await pdfPage.render({ canvasContext: fctx, viewport: vp, canvas: flat }).promise;

  const angle = (rng() < 0.5 ? -1 : 1) * rng.between(0.3, 1.0);
  const dx = rng.between(-0.012, 0.012) * width;
  const dy = rng.between(-0.01, 0.01) * height;
  const lid = 228;
  const skewed = createCanvas(width, height);
  const sctx = skewed.getContext('2d');
  sctx.fillStyle = `rgb(${lid},${lid},${lid})`;
  sctx.fillRect(0, 0, width, height);
  sctx.translate(width / 2 + dx, height / 2 + dy);
  sctx.rotate((angle * Math.PI) / 180);
  sctx.drawImage(flat, -width / 2, -height / 2);

  const rgba = sctx.getImageData(0, 0, width, height).data;
  const grey = new Uint8Array(width * height);

  const gx = rng.between(-0.1, 0.1);
  const gy = rng.between(-0.08, 0.08);
  const shade = rng.between(4, 12);
  const shadeX = rng() < 0.5 ? 0 : 1;
  const gamma = rng.between(0.9, 1.12);
  for (let y = 0, i = 0; y < height; y++) {
    const fy = y / height;
    for (let x = 0; x < width; x++, i++) {
      const fx = x / width;
      const v = 0.299 * rgba[i * 4] + 0.587 * rgba[i * 4 + 1] + 0.114 * rgba[i * 4 + 2];
      const ink = 1 - v / 255;
      const gain = 0.94 + gx * (fx - 0.5) + gy * (fy - 0.5);
      const falloff = shade * Math.pow(Math.abs(fx - shadeX), 3);
      let out = 255 - 255 * Math.pow(Math.max(0, Math.min(1, ink * gain)), gamma) - falloff - 3;
      out += rng.gauss() * (ink > 0.1 ? 5 : 1.6);
      grey[i] = out < 0 ? 0 : out > 255 ? 255 : out;
    }
  }

  const dots = rng.int(150, 420);
  for (let n = 0; n < dots; n++) {
    const cx = rng.int(0, width - 1);
    const cy = rng.int(0, height - 1);
    const radius = rng() < 0.85 ? 0.8 : rng.between(1.2, 2.4);
    const tone = rng.between(30, 150);
    const rr = Math.ceil(radius);
    for (let oy = -rr; oy <= rr; oy++) {
      for (let ox = -rr; ox <= rr; ox++) {
        if (ox * ox + oy * oy > radius * radius + 0.3) continue;
        const px = cx + ox;
        const py = cy + oy;
        if (px < 0 || py < 0 || px >= width || py >= height) continue;
        const k = py * width + px;
        grey[k] = Math.min(grey[k], tone + rng.between(-20, 20));
      }
    }
  }
  const hairs = rng.int(0, 2);
  for (let n = 0; n < hairs; n++) {
    let px = rng.between(0, width);
    let py = rng.between(0, height);
    let dir = rng.between(0, Math.PI * 2);
    const len = rng.int(40, 160);
    for (let s = 0; s < len; s++) {
      dir += rng.between(-0.15, 0.15);
      px += Math.cos(dir);
      py += Math.sin(dir);
      const k = Math.round(py) * width + Math.round(px);
      if (k >= 0 && k < grey.length) grey[k] = Math.min(grey[k], 120);
    }
  }

  return sharp(grey, { raw: { width, height, channels: 1 } })
    .blur(0.55)
    .toColourspace('b-w')
    .jpeg({ quality, mozjpeg: true, chromaSubsampling: '4:4:4' })
    .withMetadata({ density: dpi })
    .toBuffer();
}

// Rasterises every page and rebuilds the document as an image-only PDF with no text layer.
export async function scan(pdfBytes, { dpi = 200, rng, quality = 68, producer, scannedOn }) {
  const source = await getDocument({ data: new Uint8Array(pdfBytes), ...assets }).promise;
  const out = await PDFDocument.create();
  out.setProducer(producer);
  out.setCreator(producer);
  out.setCreationDate(scannedOn);
  out.setModificationDate(scannedOn);
  for (let i = 1; i <= source.numPages; i++) {
    const jpeg = await scanPage(await source.getPage(i), { dpi, rng, quality });
    const image = await out.embedJpg(jpeg);
    const page = out.addPage(A4);
    page.drawImage(image, { x: 0, y: 0, width: A4[0], height: A4[1] });
  }
  return out.save({ useObjectStreams: true });
}
