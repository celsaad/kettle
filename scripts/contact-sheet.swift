// A contact sheet of screenshots, for layout-shots.sh (#687): every image scaled to one tile height, laid
// out in rows of a fixed count on a grey ground, written as one PNG. Core Graphics, so macOS only;
// layout-shots.sh uses ImageMagick's montage elsewhere.
//
// Usage: swiftc -O contact-sheet.swift -o contact-sheet
//        contact-sheet <out.png> <tile height px> <columns> <in.png>...
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let args = CommandLine.arguments
guard args.count >= 5, let height = Double(args[2]), let columns = Int(args[3]), columns > 0 else {
    FileHandle.standardError.write("usage: contact-sheet <out.png> <tile height> <columns> <in.png>...\n".data(using: .utf8)!)
    exit(2)
}
let images: [CGImage] = args[4...].compactMap { path in
    guard let source = CGImageSourceCreateWithURL(URL(fileURLWithPath: path) as CFURL, nil) else { return nil }
    return CGImageSourceCreateImageAtIndex(source, 0, nil)
}
guard !images.isEmpty else { exit(1) }
let tileHeight = CGFloat(height)
let gap: CGFloat = 16
let widths = images.map { CGFloat($0.width) * tileHeight / CGFloat($0.height) }
let tileWidth = widths.max() ?? 1
let rows = (images.count + columns - 1) / columns
let width = Int(CGFloat(columns) * (tileWidth + gap) + gap)
let sheetHeight = Int(CGFloat(rows) * (tileHeight + gap) + gap)
let context = CGContext(
    data: nil, width: width, height: sheetHeight, bitsPerComponent: 8, bytesPerRow: 0,
    space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
)!
context.setFillColor(CGColor(red: 0.5, green: 0.5, blue: 0.5, alpha: 1))
context.fill(CGRect(x: 0, y: 0, width: width, height: sheetHeight))
context.interpolationQuality = .high
for (i, image) in images.enumerated() {
    let row = i / columns, column = i % columns
    let x = gap + CGFloat(column) * (tileWidth + gap)
    // Core Graphics counts y up from the bottom, so the first row is drawn at the top.
    let y = CGFloat(sheetHeight) - gap - CGFloat(row + 1) * tileHeight - CGFloat(row) * gap
    context.draw(image, in: CGRect(x: x, y: y, width: widths[i], height: tileHeight))
}
let destination = CGImageDestinationCreateWithURL(
    URL(fileURLWithPath: args[1]) as CFURL, UTType.png.identifier as CFString, 1, nil
)!
CGImageDestinationAddImage(destination, context.makeImage()!, nil)
exit(CGImageDestinationFinalize(destination) ? 0 : 1)
