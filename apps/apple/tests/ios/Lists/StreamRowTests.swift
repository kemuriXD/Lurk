import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// A row keeps its height whatever a channel puts in it. The measures are the phone's; Apple TV has its own.
@MainActor
struct StreamRowTests {
    static let hard: [Lurk.core.model.Stream] = [
        sampleStream(picture: nil),
        sampleStream(title: String(repeating: "🎄", count: 200)),
        sampleStream("قناة_تجريبية_طويلة_جدا_للاختبار", title: "بث مباشر الآن", category: "دردشة"),
        sampleStream(String(repeating: "Longname", count: 12), category: String(repeating: "Category ", count: 20)),
        sampleStream(title: "", category: nil, viewers: 0),
    ]

    @Test(arguments: hard.indices)
    func aRowIsSeventyFourHighAndAsWideAsItIsGiven(index: Int) {
        let size = measure(StreamRow(row: StreamRowModel(Self.hard[index])) {}, width: 362)
        #expect(size == CGSize(width: 362, height: 74))
    }

    @Test func aRowGrowsWithLargerText() {
        let row = StreamRow(row: StreamRowModel(sampleStream())) {}.environment(\.dynamicTypeSize, .xxxLarge)
        let size = measure(row, width: 362)
        #expect(size.height > 80)
        #expect(size.width == 362)
    }

    private func measure(_ view: some View, width: CGFloat) -> CGSize {
        let host = UIHostingController(rootView: view)
        host.safeAreaRegions = []
        let size = host.sizeThatFits(in: CGSize(width: width, height: .greatestFiniteMagnitude))
        return CGSize(width: size.width.rounded(), height: size.height.rounded())
    }
}
