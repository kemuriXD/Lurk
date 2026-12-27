import AVFoundation
import LurkShared

/// Why a stream stopped, as far as it matters to what happens next.
struct Failure {
    let state: apple.ApplePlayerState
    /// Domains and numbers only. The system's own texts can hold the address.
    let description: String

    /// `playlist`: the core could not get the last playlist that was asked for.
    init(_ error: NSError?, playlist: Bool) {
        let chain = Self.chain(error)
        let canPass = playlist || chain.contains(where: Self.canPass)
        state = canPass ? .NETWORK_FAILED : .STREAM_FAILED
        let codes = chain.map { "\($0.domain) \($0.code)" }.joined(separator: " under ")
        description = (playlist ? "no playlist, " : "") + (codes.isEmpty ? "no error given" : codes)
    }

    private static func chain(_ error: NSError?) -> [NSError] {
        var chain: [NSError] = []
        var next = error
        while let error = next, chain.count < 5 {
            chain.append(error)
            next = error.userInfo[NSUnderlyingErrorKey] as? NSError
        }
        return chain
    }

    /// Whether loading it again later can help.
    private static func canPass(_ error: NSError) -> Bool {
        switch error.domain {
        case NSURLErrorDomain: true
        case AVFoundationErrorDomain: passing.contains(AVError.Code(rawValue: error.code) ?? .unknown)
        case "CoreMediaErrorDomain": missing.contains(error.code)
        default: false
        }
    }

    private static let passing: Set<AVError.Code> = [
        .contentIsUnavailable, .failedToLoadMediaData, .mediaServicesWereReset, .noLongerPlayable,
        .serverIncorrectlyConfigured,
    ]

    /// Undocumented, from what AVPlayer reports when a server answers a piece with 403, 404, 503 or something else,
    /// when it doesn't answer, and when a playlist stands still.
    private static let missing: Set<Int> = [-12660, -12938, -12661, -12666, -12889, -12888]
}
