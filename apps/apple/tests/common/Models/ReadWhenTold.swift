import Observation

/// What a view gets that is drawn again at the very moment it is told of a change. SwiftUI on 18 does that now and
/// then, and never draws it again for the same change.
@MainActor
final class ReadWhenTold<Value: Sendable> {
    private(set) var value: Value?

    init(_ read: @escaping @MainActor () -> Value) {
        withObservationTracking {
            _ = read()
        } onChange: { [self] in
            MainActor.assumeIsolated { value = read() }
        }
    }
}
