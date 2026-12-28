import { PDFDocument, PDFName, StandardFonts } from 'pdf-lib';
import fontkit from '@pdf-lib/fontkit';
import { Pen, INK } from './pen.mjs';

const plain = (v) => (v && typeof v === 'object' && 'value' in v ? v.value : v);

function widgetsOf(doc, form, name) {
  const field = form.getField(name);
  const pages = doc.getPages();
  return field.acroField.getWidgets().map((w) => ({
    page: pages.findIndex((p) => p.ref === w.P()),
    rect: w.getRectangle(),
    onValue: w.getOnValue()?.decodeText?.() ?? w.getOnValue()?.asString?.()?.replace(/^\//, ''),
  }));
}

function optionTarget(option) {
  return Array.isArray(option) ? { name: option[0], on: option[1] } : { name: option, on: undefined };
}

const setSize = (field, size) => {
  if (!field.acroField.getDefaultAppearance()) field.acroField.setDefaultAppearance('/Helv 12 Tf 0 g');
  field.setFontSize(size);
};

const isoToDigits = (iso) => {
  const [y, m, d] = iso.split('-');
  return { d, m, y, all: `${d}${m}${y}` };
};

// Fills one official form and returns it flattened, so its pages can be copied into the scan.
export async function fillForm({ bytes, catalogue, values, style, rng, handFont }) {
  const doc = await PDFDocument.load(bytes);
  doc.registerFontkit(fontkit);
  const form = doc.getForm();
  const helv = await doc.embedFont(StandardFonts.Helvetica);
  const hand = style === 'hand' ? await doc.embedFont(handFont) : null;
  const pen = new Pen(hand ?? helv, rng);
  const drawings = [];
  const pages = () => doc.getPages();

  const rectOf = (name) => widgetsOf(doc, form, name)[0];

  const text = (name, value, { multi = false } = {}) => {
    if (value == null || value === '') return;
    if (style === 'hand' || (typeof value === 'object')) {
      const w = rectOf(name);
      drawings.push(() => handwrite(pages()[w.page], w.rect, value, multi));
      return;
    }
    const field = form.getTextField(name);
    if (multi || String(value).includes('\n')) {
      field.enableMultiline();
      setSize(field, 10);
    } else {
      field.disableMultiline?.();
      const w = rectOf(name).rect.width - 6;
      const fit = w / helv.widthOfTextAtSize(String(value), 1);
      setSize(field, Math.min(11, Math.floor(fit * 10) / 10));
    }
    field.setText(String(value));
  };

  const handwrite = (page, rect, value, multi) => {
    const v = typeof value === 'object' ? value : { value };
    const r = { ...rect };
    if (v.outside) {
      r.x += v.outside.dx ?? 0;
      r.y += v.outside.dy ?? 0;
    }
    if (v.struck) {
      const size = pen.size;
      const y = r.y + r.height * 0.25;
      const x = r.x + 4;
      pen.line(page, x, y, v.struck, { size });
      pen.strike(page, x, y, pen.width(v.struck, size), size);
      const after = { ...r, x: r.x + pen.width(v.struck, size) + 12, width: r.width - pen.width(v.struck, size) - 12 };
      pen.box(page, after, v.value);
      return;
    }
    if (multi) pen.box(page, r, v.value, { size: 12 });
    else pen.box(page, r, v.value);
  };

  const comb = (name, raw) => {
    if (!raw) return;
    const field = form.getTextField(name);
    const value = raw.length > field.getMaxLength() ? raw.replace(/\s+/g, '') : raw;
    if (style === 'hand') {
      const w = rectOf(name);
      drawings.push(() => pen.comb(pages()[w.page], w.rect, field.getMaxLength(), value));
      return;
    }
    setSize(field, 11);
    field.setText(value);
  };

  const tick = (option) => {
    const { name, on } = optionTarget(option);
    const widgets = widgetsOf(doc, form, name);
    const target = widgets.find((w) => on === undefined || w.onValue === on) ?? widgets[0];
    if (style === 'hand') {
      drawings.push(() => pen.tick(pages()[target.page], target.rect));
      return;
    }
    const acro = form.getField(name).acroField;
    const onName = PDFName.of(target.onValue);
    acro.dict.set(PDFName.of('V'), onName);
    for (const w of acro.getWidgets()) {
      const wOn = w.getOnValue();
      w.setAppearanceState(wOn && wOn.toString() === onName.toString() ? onName : PDFName.of('Off'));
    }
  };

  const known = new Set(catalogue.questions.map((q) => q.key));
  const unknown = Object.keys(values).filter((k) => !known.has(k));
  if (unknown.length) throw new Error(`${catalogue.id} has no question ${unknown.join(', ')}`);

  for (const q of catalogue.questions) {
    const value = values[q.key];
    if (value == null || q.kind === 'readonly') continue;
    switch (q.kind) {
      case 'text': text(q.field, value); break;
      case 'multi': text(q.field, value, { multi: true }); break;
      case 'comb': comb(q.field, value); break;
      case 'date8': comb(q.field, isoToDigits(value).all); break;
      case 'date3': {
        const { d, m, y } = isoToDigits(value);
        [d, m, y].forEach((part, i) => text(q.fields[i], part));
        break;
      }
      case 'name':
        text(q.fields[0], value.first);
        text(q.fields[1], value.last);
        break;
      case 'address': {
        const parts = [value.line1, value.line2, value.town, value.county];
        parts.forEach((part, i) => text(q.fields[i], part));
        comb(q.fields[4], value.postcode);
        break;
      }
      case 'tick': if (plain(value)) tick(q.field); break;
      case 'one':
        if (q.parent) tick(q.parent);
        tick(q.options[plain(value)]);
        break;
      case 'many': for (const label of value) tick(q.options[label]); break;
      case 'mark': {
        const w = rectOf(q.options[value]);
        drawings.push(() => pen.ring(pages()[w.page], w.rect));
        break;
      }
      case 'signature': {
        const w = rectOf(q.field);
        drawings.push(() => pen.signature(pages()[w.page], w.rect, value));
        break;
      }
      default: throw new Error(`unknown kind ${q.kind} for ${q.key}`);
    }
  }

  form.updateFieldAppearances(helv);
  form.flatten();
  for (const draw of drawings) draw();
  return doc;
}

const emptyFor = (q) => {
  switch (q.kind) {
    case 'tick': return false;
    case 'many': return [];
    case 'name': return { first: null, last: null };
    case 'address': return { line1: null, line2: null, town: null, county: null, postcode: null };
    default: return null;
  }
};

const expectedValue = (q, value) => {
  if (value == null) return emptyFor(q);
  if (q.kind === 'tick') return Boolean(plain(value));
  if (q.kind === 'address' || q.kind === 'name') {
    const parts = Object.fromEntries(Object.entries(value).map(([k, v]) => [k, plain(v) || null]));
    return { ...emptyFor(q), ...parts };
  }
  if (q.kind === 'comb' && q.prefix) return `${q.prefix}${value}`;
  return plain(value);
};

export function expectedFor(catalogue, values, firstScanPage) {
  const out = {};
  for (const q of catalogue.questions) {
    const value = values[q.key];
    const entry = {
      form: catalogue.id,
      formPage: q.page,
      scanPage: firstScanPage + q.page - 1,
      question: q.q,
      kind: q.kind === 'readonly' ? 'court-only' : q.kind,
      value: q.kind === 'readonly' ? null : expectedValue(q, value),
    };
    const marked = value && typeof value === 'object' && !Array.isArray(value)
      ? ('value' in value ? [['', value]] : Object.entries(value).filter(([, v]) => v && typeof v === 'object'))
      : [];
    for (const [part, v] of marked) {
      if (v.struck) entry.crossedOut = part ? { [part]: v.struck } : v.struck;
      if (v.outside) entry.writtenOutsideBox = part || true;
    }
    if (q.key === '38' && value) entry.canonical = `HWF-${value.slice(0, 3)}-${value.slice(3)}`;
    out[q.key] = entry;
  }
  return out;
}

export { INK };
