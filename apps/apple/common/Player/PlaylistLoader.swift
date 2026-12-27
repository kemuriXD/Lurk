import AVFoundation

/// Answers AVPlayer's requests for the playlists of one load. The core fetches and rewrites them; the pieces in them
/// have full addresses, so AVPlayer loads those by itself.
///
/// An address holds a grant, so it appears in no log line and no error here. AVFoundation tries an address by itself
/// when nobody answers for it, or when the answer is no playlist, and the system then logs it in full. So every request
/// gets an answer, and only a playlist is passed on.
final class PlaylistLoader: NSObject, AVAssetResourceLoaderDelegate, @unchecked Sendable {
    typealias Fetch = @Sendable (_ address: String) async throws -> String?

    private static let scheme = "lurkhls"
    /// An error of our own: the core's could name what failed.
    private static let unavailable = URLError(.resourceUnavailable)

    /// Where AVFoundation asks. Everything below is only touched here.
    let queue = DispatchQueue(label: "io.github.kemurixd.lurk.playlists")
    private let fetch: Fetch
    private var running: [ObjectIdentifier: (request: AVAssetResourceLoadingRequest, task: Task<Void, Never>)] = [:]
    private var isStopped = false
    private var lastFailed = false

    init(fetch: @escaping Fetch) {
        self.fetch = fetch
    }

    /// Whether the newest answer was that the playlist can't be had. AVPlayer reports that in many ways.
    var hasFailed: Bool { queue.sync { lastFailed } }

    /// Ends every request that is still waiting. Nothing is asked for after this.
    func stop() {
        queue.async { [self] in
            isStopped = true
            running.values.forEach {
                $0.task.cancel()
                $0.request.finishLoading(with: Self.unavailable)
            }
            running = [:]
        }
    }

    func resourceLoader(
        _: AVAssetResourceLoader, shouldWaitForLoadingOfRequestedResource request: AVAssetResourceLoadingRequest
    ) -> Bool {
        guard let url = request.request.url, url.scheme == Self.scheme else { return false }
        guard !isStopped else {
            request.finishLoading(with: Self.unavailable)
            return true
        }
        let address = url.absoluteString
        let fetch = fetch
        let task = Task { [weak self, queue] in
            let text = try? await fetch(address)
            queue.async { self?.answer(request, with: text) }
        }
        running[ObjectIdentifier(request)] = (request, task)
        return true
    }

    func resourceLoader(_: AVAssetResourceLoader, didCancel request: AVAssetResourceLoadingRequest) {
        running.removeValue(forKey: ObjectIdentifier(request))?.task.cancel()
    }

    private func answer(_ request: AVAssetResourceLoadingRequest, with text: String?) {
        // One that was cancelled or stopped meanwhile isn't there any more.
        guard running.removeValue(forKey: ObjectIdentifier(request)) != nil else { return }
        guard let text, text.hasPrefix("#EXTM3U") else {
            lastFailed = true
            request.finishLoading(with: Self.unavailable)
            return
        }
        lastFailed = false
        let data = Data(text.utf8)
        request.contentInformationRequest?.contentType = "public.m3u-playlist"
        request.contentInformationRequest?.contentLength = Int64(data.count)
        request.dataRequest?.respond(with: data)
        request.finishLoading()
    }
}
