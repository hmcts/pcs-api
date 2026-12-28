import { rgb, StandardFonts } from 'pdf-lib';
import { Pen, Typewriter } from './pen.mjs';

const money = (n) => n.toLocaleString('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

// Builds the rows of a rent account from a list of [date, description, due, paid] entries, keeping a running balance.
export function rentAccount(openingBalance, entries) {
  let balance = openingBalance;
  return entries.map(([date, description, due, paid]) => {
    balance = Math.round((balance + due - paid) * 100) / 100;
    return { date, description, due: due ? money(due) : '', paid: paid ? money(paid) : '', balance: money(balance) };
  });
}

const ukDate = (iso) => iso.split('-').reverse().join('/');

// Adds an attached rent arrears schedule page: a heading, the parties, a ruled table and a signed total.
export async function addArrearsSchedule(doc, schedule, { style, rng, handFont }) {
  const page = doc.addPage([595.28, 841.89]);
  const bold = await doc.embedFont(StandardFonts.HelveticaBold);
  const regular = await doc.embedFont(StandardFonts.Helvetica);
  const writer = style === 'hand' ? new Pen(await doc.embedFont(handFont), rng, { size: 11.5 }) : new Typewriter(regular, { size: 9.5 });
  const black = rgb(0, 0, 0);

  let y = 790;
  page.drawText(schedule.title, { x: 50, y, size: 15, font: bold, color: black });
  y -= 24;
  for (const [label, value] of schedule.header) {
    page.drawText(`${label}:`, { x: 50, y, size: 10, font: bold, color: black });
    writer.line(page, 160, y, value);
    y -= 17;
  }

  const cols = [
    { title: 'Date', width: 72 },
    { title: 'Description', width: 175 },
    { title: 'Amount due (£)', width: 82, right: true },
    { title: 'Amount paid (£)', width: 82, right: true },
    { title: 'Balance (£)', width: 84, right: true },
  ];
  const left = 50;
  const rowH = 21;
  const top = y - 12;
  const tableWidth = cols.reduce((s, c) => s + c.width, 0);
  const rows = schedule.rows.length + 1;

  page.drawRectangle({ x: left, y: top - rowH, width: tableWidth, height: rowH, color: rgb(0.88, 0.88, 0.88) });
  for (let i = 0; i <= rows; i++) {
    page.drawLine({ start: { x: left, y: top - i * rowH }, end: { x: left + tableWidth, y: top - i * rowH }, thickness: i <= 1 || i === rows ? 1 : 0.5, color: black });
  }
  let x = left;
  for (const c of [...cols, null]) {
    page.drawLine({ start: { x, y: top }, end: { x, y: top - rows * rowH }, thickness: 0.8, color: black });
    if (c) {
      page.drawText(c.title, { x: x + 4, y: top - rowH + 7, size: 9, font: bold, color: black });
      x += c.width;
    }
  }

  schedule.rows.forEach((row, i) => {
    const baseline = top - (i + 2) * rowH + 7;
    const cells = [ukDate(row.date), row.description, row.due, row.paid, row.balance];
    let cx = left;
    cells.forEach((cell, j) => {
      const c = cols[j];
      if (cell) {
        const w = writer.width(cell);
        writer.line(page, c.right ? cx + c.width - w - 6 : cx + 4, baseline, cell);
      }
      cx += c.width;
    });
  });

  y = top - rows * rowH - 26;
  page.drawText(schedule.totalLabel, { x: left, y, size: 10.5, font: bold, color: black });
  writer.line(page, left + bold.widthOfTextAtSize(schedule.totalLabel, 10.5) + 8, y, `£${schedule.rows.at(-1).balance}`);
  y -= 36;
  if (schedule.signedBy) {
    page.drawText('Signed:', { x: left, y, size: 10, font: bold, color: black });
    new Pen(regular, rng).signature(page, { x: left + 50, y: y - 10, width: 150, height: 34 }, schedule.signedBy);
    page.drawText('Date:', { x: left + 260, y, size: 10, font: bold, color: black });
    writer.line(page, left + 295, y, ukDate(schedule.signedOn));
  }
  return page;
}
