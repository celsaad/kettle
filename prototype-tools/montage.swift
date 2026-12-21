import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers
// montage <out.png> <tileHeight> <columns> <in.png>...
let a = CommandLine.arguments
let out = a[1]; let th = CGFloat(Double(a[2])!); let cols = Int(a[3])!
let imgs: [CGImage] = a[4...].compactMap { p in
  guard let s = CGImageSourceCreateWithURL(URL(fileURLWithPath: p) as CFURL, nil) else { return nil }
  return CGImageSourceCreateImageAtIndex(s, 0, nil) }
let gap: CGFloat = 16
let widths = imgs.map { CGFloat($0.width) * th / CGFloat($0.height) }
let tw = widths.max() ?? 1
let rows = (imgs.count + cols - 1) / cols
let W = Int(CGFloat(cols) * (tw + gap) + gap), H = Int(CGFloat(rows) * (th + gap) + gap)
let ctx = CGContext(data: nil, width: W, height: H, bitsPerComponent: 8, bytesPerRow: 0,
  space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
ctx.setFillColor(CGColor(red: 0.5, green: 0.5, blue: 0.5, alpha: 1)); ctx.fill(CGRect(x: 0, y: 0, width: W, height: H))
ctx.interpolationQuality = .high
for (i, im) in imgs.enumerated() {
  let r = i / cols, c = i % cols
  let x = gap + CGFloat(c) * (tw + gap), y = CGFloat(H) - gap - CGFloat(r + 1) * th - CGFloat(r) * gap
  ctx.draw(im, in: CGRect(x: x, y: y, width: widths[i], height: th))
}
let dst = CGImageDestinationCreateWithURL(URL(fileURLWithPath: out) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(dst, ctx.makeImage()!, nil); CGImageDestinationFinalize(dst)
