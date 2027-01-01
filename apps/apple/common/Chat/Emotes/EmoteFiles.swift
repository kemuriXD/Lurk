import CryptoKit
import Foundation

/// The files of emotes and badges, kept on disk between starts. What an address holds never changes, so a file stays
/// until the room is needed.
actor EmoteFiles {
    private let folder: URL?
    private let limit: Int
    private let fetch: @Sendable (URL) async throws -> Data
    private var running: [String: Task<Data, any Error>] = [:]
    /// What all files take, once it has been counted.
    private var used: Int?

    init(
        folder: URL? = EmoteFiles.caches, limit: Int = 250 << 20,
        fetch: @escaping @Sendable (URL) async throws -> Data = { try await CappedDownload.data(from: $0) }
    ) {
        self.folder = folder
        self.limit = limit
        self.fetch = fetch
    }

    static var caches: URL? {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?
            .appending(path: "ChatPictures", directoryHint: .isDirectory)
    }

    /// From disk, or else from the service and then kept.
    func data(at address: String) async throws -> Data {
        if let kept = read(address) { return kept }
        if let task = running[address] { return try await task.value }
        guard let url = URL(string: address), url.scheme == "https" || url.isFileURL else { throw URLError(.badURL) }
        let task = Task { [fetch] in try await fetch(url) }
        running[address] = task
        defer { running[address] = nil }
        let data = try await task.value
        write(data, address)
        return data
    }

    /// The file is no good. It is fetched again when it's next asked for.
    func forget(_ address: String) {
        guard let file = file(address) else { return }
        try? FileManager.default.removeItem(at: file)
        used = nil
    }

    /// The name on disk doesn't give away what was watched.
    private func file(_ address: String) -> URL? {
        let name = SHA256.hash(data: Data(address.utf8)).map { String(format: "%02x", $0) }.joined()
        return folder?.appending(path: name)
    }

    private func read(_ address: String) -> Data? {
        guard let file = file(address), let data = try? Data(contentsOf: file) else { return nil }
        // The ones not used for longest go first.
        try? FileManager.default.setAttributes([.modificationDate: Date()], ofItemAtPath: file.path)
        return data
    }

    private func write(_ data: Data, _ address: String) {
        guard let folder, let file = file(address) else { return }
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        guard (try? data.write(to: file, options: .atomic)) != nil else { return }
        let total = (used ?? count().reduce(0) { $0 + $1.size } - data.count) + data.count
        used = total > limit ? trimmed() : total
    }

    private struct Entry {
        let file: URL
        let size: Int
        let at: Date
    }

    private func count() -> [Entry] {
        guard let folder else { return [] }
        let keys: Set<URLResourceKey> = [.fileSizeKey, .contentModificationDateKey]
        let files = try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: Array(keys))
        return (files ?? []).compactMap { file in
            guard let facts = try? file.resourceValues(forKeys: keys) else { return nil }
            return Entry(file: file, size: facts.fileSize ?? 0, at: facts.contentModificationDate ?? .distantPast)
        }
    }

    /// Makes room, a little more than needed so that it isn't done again at once. Returns what is left.
    private func trimmed() -> Int {
        let entries = count().sorted { $0.at < $1.at }
        var total = entries.reduce(0) { $0 + $1.size }
        for entry in entries where total > limit / 10 * 9 {
            try? FileManager.default.removeItem(at: entry.file)
            total -= entry.size
        }
        return total
    }
}

/// Fetches one file and gives up as soon as it is bigger than an emote can be. Nothing about the viewer goes along.
final class CappedDownload: NSObject, URLSessionDataDelegate {
    static let most = 8 << 20

    private static let session: URLSession = {
        let setup = URLSessionConfiguration.ephemeral
        setup.urlCache = nil
        setup.httpShouldSetCookies = false
        setup.timeoutIntervalForRequest = 20
        setup.timeoutIntervalForResource = 60
        return URLSession(configuration: setup)
    }()

    private let most: Int
    private let done: CheckedContinuation<Data, any Error>
    private var data = Data()

    private init(most: Int, done: CheckedContinuation<Data, any Error>) {
        self.most = most
        self.done = done
    }

    static func data(from url: URL, most: Int = most, over session: URLSession = session) async throws -> Data {
        try await withCheckedThrowingContinuation { done in
            let task = session.dataTask(with: url)
            task.delegate = CappedDownload(most: most, done: done)
            task.resume()
        }
    }

    func urlSession(
        _: URLSession, dataTask _: URLSessionDataTask, didReceive response: URLResponse
    ) async -> URLSession.ResponseDisposition {
        let isFound = (response as? HTTPURLResponse).map { (200..<300).contains($0.statusCode) } ?? true
        return isFound && response.expectedContentLength <= Int64(most) ? .allow : .cancel
    }

    func urlSession(_: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        self.data += data
        if self.data.count > most { dataTask.cancel() }
    }

    func urlSession(_: URLSession, task _: URLSessionTask, didCompleteWithError error: (any Error)?) {
        if let error { done.resume(throwing: error) } else { done.resume(returning: data) }
    }
}
