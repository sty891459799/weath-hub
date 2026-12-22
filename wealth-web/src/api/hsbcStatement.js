const months = 'JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC'.split(' ')
function date(raw) {
  const [, day, month, year] = /^(\d{1,2})([A-Z]{3})(\d{2}|\d{4})$/.exec(raw)
  return [year.length === 2 ? '20' + year : year, String(months.indexOf(month) + 1).padStart(2, '0'), day.padStart(2, '0')].join('-')
}

export function extractTrades(pages) {
  const rows = []
  let skipped = 0
  let symbol
  for (const page of pages) {
    const section = page.split(/Transaction\s+summary/i).at(-1)
    if (section === page) continue
    let cursor = 0
    for (const m of section.matchAll(/Reference:\s*([A-Z0-9-]+)\s+Type:\s*([A-Z]+)/gi)) {
      const block = section.slice(cursor, m.index).trim()
      cursor = m.index + m[0].length
      const ticker = block.match(/(?:^|\n)([A-Z][A-Z0-9.]{0,15})[^\S\n]+[^\n]+\(SHS\)/)
      if (ticker) symbol = ticker[1]
      const data = block.match(/(\d{1,2}[A-Z]{3}\d{2,4})\s+(\d{1,2}[A-Z]{3}\d{2,4})\s+USD\s+([\d,.]+)\s+([\d,.]+)\s+USD\s+(-?[\d,.]+)$/)
      const side = { PUR: 'BUY', SAL: 'SELL' }[m[2]]
      const quantity = Number(data?.[4]?.replaceAll(',', ''))
      if (!symbol || !data || !side || !Number.isSafeInteger(quantity) || quantity <= 0) {
        skipped++
        continue
      }
      rows.push({ symbol, side, tradeDate: date(data[1]), settlementDate: date(data[2]), price: data[3].replaceAll(',', ''),
        quantity, settlementAmount: data[5].replaceAll(',', ''), sourceRef: 'HSBC:' + m[1] })
    }
  }
  return { rows, skipped }
}

export async function readStatement(file) {
  const pdfjs = await import('pdfjs-dist')
  const { default: worker } = await import('pdfjs-dist/build/pdf.worker.min.mjs?url')
  pdfjs.GlobalWorkerOptions.workerSrc = worker
  const task = pdfjs.getDocument({ data: await file.arrayBuffer() })
  try {
    const pdf = await task.promise
    const pages = []
    for (let i = 1; i <= pdf.numPages; i++) {
      const content = await (await pdf.getPage(i)).getTextContent()
      pages.push(content.items.map(item => item.str + (item.hasEOL ? '\n' : ' ')).join(''))
    }
    return extractTrades(pages)
  } finally {
    await task.destroy()
  }
}
