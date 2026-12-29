export function tradeMarkerLabels(chart, series, getMarkers) {
  const renderer = {
    draw(target) {
      target.useMediaCoordinateSpace(({ context, mediaSize }) => {
        const occupied = []
        context.save()
        context.font = '600 12px system-ui, sans-serif'
        context.textAlign = 'center'
        context.textBaseline = 'middle'
        for (const marker of getMarkers()) {
          const x = chart.timeScale().timeToCoordinate(marker.time)
          const y = series.priceToCoordinate(marker.price)
          if (x == null || y == null || x < 0 || x > mediaSize.width || y < 0 || y > mediaSize.height) continue
          const left = Math.min(Math.max(0, x - 20), Math.max(0, mediaSize.width - 40))
          const below = y < 34
          const top = below ? y + 10 : y - 32
          if (top + 22 > mediaSize.height || occupied.some(box =>
            left < box.left + 44 && left + 44 > box.left && top < box.top + 26 && top + 26 > box.top)) continue
          occupied.push({ left, top })
          const tip = Math.min(left + 34, Math.max(left + 6, x))
          const edge = below ? top : top + 22
          context.fillStyle = marker.color
          context.globalAlpha = 0.78
          context.beginPath()
          context.roundRect(left, top, 40, 22, 5)
          context.fill()
          context.beginPath()
          context.moveTo(tip - 4, edge)
          context.lineTo(tip + 4, edge)
          context.lineTo(x, below ? y + 4 : y - 4)
          context.closePath()
          context.fill()
          context.globalAlpha = 1
          context.fillStyle = '#fff'
          context.fillText(marker.label, left + 20, top + 11)
        }
        context.restore()
      })
    },
  }
  return { paneViews: () => [{ zOrder: () => 'top', renderer: () => renderer }] }
}
