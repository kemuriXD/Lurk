import Testing

@testable import LurkApple

/// The movement as it was signed off, at chosen moments. The numbers come from the drawing it was signed off with.
struct OpeningPoseTests {
    private func expectPose(at millis: Double, _ wanted: OpeningPose, at place: SourceLocation = #_sourceLocation) {
        let pose = OpeningPose(at: millis / 1000)
        let values: [(String, KeyPath<OpeningPose, Double>)] = [
            ("zoom", \.zoom), ("top", \.top), ("foot", \.foot), ("face", \.face), ("lookX", \.lookX),
            ("lookY", \.lookY), ("lid", \.lid), ("hole", \.hole), ("app", \.app), ("dim", \.dim),
        ]
        for (name, value) in values {
            let isRight = abs(pose[keyPath: value] - wanted[keyPath: value]) < 0.002
            #expect(isRight, "\(name) is \(pose[keyPath: value]) at \(millis) ms", sourceLocation: place)
        }
    }

    /// Before the face comes out, it looks away from the wall.
    private func behindTheWall(zoom: Double = 1, top: Double = 1, foot: Double = 1, face: Double = 0) -> OpeningPose {
        OpeningPose(zoom: zoom, top: top, foot: foot, face: face, lookX: 1, lookY: 0.43)
    }

    @Test func startsWithNothing() {
        expectPose(at: 0, behindTheWall(zoom: 0, top: 0, foot: 0))
    }

    @Test func theWallGoesUp() {
        expectPose(at: 60, behindTheWall(zoom: 0.9884, top: 0, foot: 0))
        expectPose(at: 120, behindTheWall(zoom: 1.0018, top: 0.3972, foot: 0))
        expectPose(at: 200, behindTheWall(top: 0.9459, foot: 0))
    }

    @Test func theFootRollsOutALittleTooFarAndSettles() {
        expectPose(at: 300, behindTheWall(top: 1.0147, foot: 0.603))
        expectPose(at: 400, behindTheWall(foot: 1.0118))
    }

    @Test func theFaceComesOutALittleTooFarAndSettles() {
        expectPose(at: 600, behindTheWall(face: 0.8538))
        expectPose(at: 700, behindTheWall(face: 1.088))
    }

    @Test func turnsToTheViewerAndBlinks() {
        expectPose(at: 850, OpeningPose(lookX: 0.3443, lookY: 0.1481, lid: 0.1))
        expectPose(at: 900, OpeningPose(lookX: 0.0259, lookY: 0.0111, lid: 0.5091))
        expectPose(at: 960, OpeningPose(lookX: 0, lookY: 0))
    }

    @Test func thePupilOpensAndTheLogoGoesDark() {
        expectPose(at: 1100, OpeningPose(lookX: 0, lookY: 0, hole: 0.0564, dim: 0.0645))
        expectPose(at: 1200, OpeningPose(lookX: 0, lookY: 0, hole: 0.1995, dim: 0.7097))
        expectPose(at: 1300, OpeningPose(lookX: 0, lookY: 0, hole: 0.4798, app: 0.4583, dim: 1))
        expectPose(at: 1400, OpeningPose(lookX: 0, lookY: 0, hole: 0.8463, app: 1, dim: 1))
        expectPose(at: 1450, OpeningPose(lookX: 0, lookY: 0, hole: 1, app: 1, dim: 1))
    }

    @Test func theAppFadesInOnceTheLogoIsDark() {
        let moments = [(1.152, 0.0), (1.244, 0), (1.245, 0), (1.275, 0.25), (1.305, 0.5), (1.365, 1), (1.4, 1)]
        for (seconds, app) in moments {
            #expect(abs(OpeningPose(at: seconds).app - app) < 0.002, "at \(seconds) s")
        }
        #expect(OpeningPose(at: 1.245).dim == 1)
    }
}
