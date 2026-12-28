import { rgb, degrees } from 'pdf-lib';

export const INK = rgb(0.07, 0.09, 0.28);

// Writes like a person: each character's baseline drifts, sizes and spacing vary, and each line slopes a little.
export class Pen {
  constructor(font, rng, { size = 12.5, color = INK } = {}) {
    this.font = font;
    this.rng = rng;
    this.size = size;
    this.color = color;
  }

  width(text, size = this.size) {
    return this.font.widthOfTextAtSize(text, size) * 1.1;
  }

  line(page, x, y, text, { size = this.size, slope } = {}) {
    const r = this.rng;
    const tilt = slope ?? r.between(-0.008, 0.008);
    let cx = x + r.between(-1, 1.5);
    let drift = r.between(-1.2, 1.2);
    for (const ch of text) {
      const s = size * r.between(0.93, 1.07);
      drift += r.between(-0.35, 0.35);
      drift = Math.max(-2, Math.min(2, drift));
      if (ch !== ' ') {
        page.drawText(ch, {
          x: cx,
          y: y + drift + (cx - x) * tilt,
          size: s,
          font: this.font,
          color: this.color,
          rotate: degrees(r.between(-4, 4)),
        });
      }
      cx += this.font.widthOfTextAtSize(ch, s) * r.between(0.98, 1.1);
    }
    return cx;
  }

  wrap(text, maxWidth, size = this.size) {
    const lines = [];
    for (const para of String(text).split('\n')) {
      let current = '';
      for (const word of para.split(/\s+/).filter(Boolean)) {
        const attempt = current ? `${current} ${word}` : word;
        if (this.width(attempt, size) > maxWidth && current) {
          lines.push(current);
          current = word;
        } else {
          current = attempt;
        }
      }
      lines.push(current);
    }
    return lines;
  }

  box(page, rect, text, { size = this.size, lineHeight } = {}) {
    const lh = lineHeight ?? size * 1.32;
    const maxWidth = rect.width - 8;
    let s = size;
    let lines = this.wrap(text, maxWidth, s);
    while (lines.length * lh > rect.height + 2 && s > 8) {
      s -= 0.5;
      lines = this.wrap(text, maxWidth, s);
    }
    const singleLine = rect.height < 30 && lines.length === 1;
    let y = singleLine ? rect.y + rect.height * 0.25 : rect.y + rect.height - s - 2;
    for (const l of lines) {
      this.line(page, rect.x + 4 + this.rng.between(-1, 3), y + this.rng.between(-1, 1), l, { size: s });
      y -= (lineHeight ?? s * 1.32) * this.rng.between(0.97, 1.04);
    }
  }

  comb(page, rect, cells, text) {
    const cw = rect.width / cells;
    const chars = [...text];
    const s = Math.min(this.size + 1, rect.height * 0.62);
    chars.forEach((ch, i) => {
      if (ch === ' ') return;
      const w = this.font.widthOfTextAtSize(ch, s);
      const x = rect.x + i * cw + (cw - w) / 2 + this.rng.between(-1.5, 1.5);
      const y = rect.y + rect.height * 0.22 + this.rng.between(-1.5, 2);
      page.drawText(ch, { x, y, size: s * this.rng.between(0.92, 1.06), font: this.font, color: this.color, rotate: degrees(this.rng.between(-5, 5)) });
    });
  }

  strike(page, x, y, width, size = this.size) {
    const r = this.rng;
    for (let i = 0; i < 2; i++) {
      page.drawLine({
        start: { x: x - 2, y: y + size * 0.3 + r.between(-1.5, 1.5) },
        end: { x: x + width + 2, y: y + size * 0.35 + r.between(-1.5, 1.5) },
        thickness: 1.1,
        color: this.color,
      });
    }
  }

  tick(page, rect) {
    const r = this.rng;
    const w = rect.width;
    const h = rect.height;
    const j = () => r.between(-1.2, 1.2);
    const path = `M ${0.12 * w + j()} ${0.5 * h + j()} Q ${0.3 * w} ${0.72 * h} ${0.4 * w + j()} ${0.92 * h + j()} Q ${0.62 * w} ${0.35 * h} ${1.15 * w + j()} ${-0.25 * h + j()}`;
    page.drawSvgPath(path, { x: rect.x, y: rect.y + rect.height, borderColor: this.color, borderWidth: r.between(1.3, 1.8) });
  }

  ring(page, rect) {
    page.drawEllipse({
      x: rect.x + rect.width / 2 + this.rng.between(-1, 1),
      y: rect.y + rect.height / 2 + this.rng.between(-1, 1),
      xScale: rect.width / 2 + 3,
      yScale: rect.height / 2 + 2,
      borderColor: this.color,
      borderWidth: 1.1,
      rotate: degrees(this.rng.between(-6, 6)),
    });
  }

  signature(page, rect, name) {
    const r = this.rng;
    const h = rect.height;
    const base = h * r.between(0.58, 0.66);
    const words = name.split(/\s+/).filter(Boolean);
    let x = r.between(4, 10);
    let d = '';
    for (const word of words) {
      const cap = h * r.between(0.4, 0.55);
      const capW = r.between(9, 15);
      d += ` M ${x} ${base}`;
      d += ` C ${x + capW * 0.2} ${base - cap * 1.1} ${x + capW * 0.9} ${base - cap} ${x + capW * 0.5} ${base}`;
      d += ` C ${x + capW * 0.1} ${base - cap * 0.5} ${x + capW * 1.4} ${base - cap * 0.7} ${x + capW * 1.2} ${base + 1}`;
      x += capW * 1.2;
      const letters = Math.min(7, Math.max(2, Math.round(word.length * 0.6)));
      for (let i = 0; i < letters; i++) {
        const w = r.between(4, 9);
        const tall = r() < 0.25 ? h * r.between(0.3, 0.45) : h * r.between(0.08, 0.18);
        d += ` C ${x + w * 0.3} ${base - tall} ${x + w * 0.8} ${base - tall} ${x + w} ${base + r.between(-1, 2)}`;
        x += w;
      }
      x += r.between(6, 14);
    }
    const end = Math.min(x, rect.width - 4);
    d += ` M ${r.between(2, 12)} ${base + h * 0.22} C ${end * 0.35} ${base + h * r.between(0.18, 0.34)} ${end * 0.7} ${base + h * r.between(0.1, 0.3)} ${end + r.between(0, 10)} ${base + h * r.between(0.05, 0.2)}`;
    page.drawSvgPath(d, { x: rect.x, y: rect.y + rect.height, borderColor: this.color, borderWidth: r.between(0.9, 1.3) });
  }

}

// Types like a PDF reader would, for the parts that aren't form fields (attached pages).
export class Typewriter {
  constructor(font, { size = 10, color = rgb(0, 0, 0) } = {}) {
    this.font = font;
    this.size = size;
    this.color = color;
  }

  width(text, size = this.size) {
    return this.font.widthOfTextAtSize(text, size);
  }

  line(page, x, y, text, { size = this.size } = {}) {
    page.drawText(text, { x, y, size, font: this.font, color: this.color });
    return x + this.width(text, size);
  }
}
