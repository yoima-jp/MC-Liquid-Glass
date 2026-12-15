import AppKit
import SwiftUI

// Match the F6 grid at GUI scale 2 on a 1x display.
struct Probe: View {
    let backdrop: NSImage?

    var body: some View {
        ZStack(alignment: .topLeading) {
            Canvas { ctx, size in
                ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.white))
                for x in stride(from: 0, to: 800, by: 40) {
                    ctx.fill(Path(CGRect(x: x, y: 0, width: 8, height: 440)),
                             with: .color(Color(red: 89/255, green: 185/255, blue: 233/255)))
                }
                for y in stride(from: 0, to: 440, by: 26) {
                    ctx.fill(Path(CGRect(x: 0, y: y, width: 800, height: 4)),
                             with: .color(Color(red: 245/255, green: 140/255, blue: 100/255)))
                }
                if CommandLine.arguments.contains("--measure") {
                    // Each column encodes a known source depth. The darkest
                    // column at each output row reveals the sampled coordinate.
                    ctx.fill(Path(CGRect(x: 0, y: 0, width: 800, height: 440)), with: .color(.white))
                    for i in 0..<6 {
                        for j in 0..<24 {
                            let x = 52 + 3*i + 10*j
                            let y = 52 + 66*i + 2*j + i%2 - 4
                            for dx in [0, 400] {
                                ctx.fill(Path(CGRect(x: x+dx, y: y, width: 10, height: 2)), with: .color(.black))
                            }
                        }
                    }
                }
            }
            if let backdrop {
                Image(nsImage: backdrop).resizable().frame(width: 800, height: 440)
            }
            ForEach(0..<6) { i in
                Color.clear.frame(width: 288, height: 40)
                    .glassEffect(.clear, in: Capsule())
                    .offset(x: CGFloat(28 + 3*i), y: CGFloat(52 + 66*i))
                Color.clear.frame(width: 288, height: 40)
                    .glassEffect(.regular, in: Capsule())
                    .offset(x: CGFloat(428 + 3*i), y: CGFloat(52 + 66*i))
            }
        }.frame(width: 800, height: 440)
    }
}

let app = NSApplication.shared
app.setActivationPolicy(.regular)
let window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 800, height: 440),
                      styleMask: [.titled, .closable], backing: .buffered, defer: false)
window.title = "Liquid Glass   ·   Clear                                       Regular"
let path = CommandLine.arguments.dropFirst().first
let backdrop = path.flatMap { $0 == "--measure" ? nil : NSImage(contentsOfFile: $0) }
window.contentView = NSHostingView(rootView: Probe(backdrop: backdrop))
window.center()
window.makeKeyAndOrderFront(nil)
app.activate(ignoringOtherApps: true)
app.run()
