import Foundation
import Network

/// Serves the pieces of the made-up video from this machine to itself. AVPlayer loads pieces over HTTP only.
final class PieceServer: Sendable {
    static let shared = PieceServer()

    private let listener: NWListener
    private let queue = DispatchQueue(label: "pieces")

    private init() {
        let parameters = NWParameters.tcp
        parameters.requiredInterfaceType = .loopback
        guard let listener = try? NWListener(using: parameters) else { fatalError("No port for the test video") }
        self.listener = listener
    }

    /// Starts it if it isn't running yet, and returns the start of every piece's address.
    func address() async -> String {
        if listener.port == nil || listener.port == 0 {
            await withCheckedContinuation { ready in
                listener.stateUpdateHandler = { [listener] state in
                    guard case .ready = state else { return }
                    listener.stateUpdateHandler = nil
                    ready.resume()
                }
                listener.newConnectionHandler = { [weak self] in self?.serve($0) }
                listener.start(queue: queue)
            }
        }
        return "http://127.0.0.1:\(listener.port?.rawValue ?? 0)"
    }

    private func serve(_ connection: NWConnection) {
        connection.start(queue: queue)
        answer(connection)
    }

    /// One request after another, as long as AVPlayer keeps the connection.
    private func answer(_ connection: NWConnection) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] data, _, done, error in
            guard let data, error == nil, !done else { return connection.cancel() }
            let path = String(bytes: data, encoding: .utf8)?.split(separator: " ").dropFirst().first ?? ""
            let name = path.split(separator: "?").first?.dropFirst().split(separator: ".").first.map(String.init)
            var reply = Data("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".utf8)
            if let name, let body = Self.piece(name) {
                reply = Data(
                    "HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nContent-Length: \(body.count)\r\n\r\n".utf8)
                reply += body
            }
            connection.send(content: reply, completion: .contentProcessed { _ in self?.answer(connection) })
        }
    }

    private static func piece(_ name: String) -> Data? {
        // Not .ts: Xcode takes those for TypeScript and leaves them out.
        return Bundle(for: Fixtures.self).url(forResource: name, withExtension: "mpegts")
            .flatMap { try? Data(contentsOf: $0) }
    }
}

/// Only here to find the files that belong to the tests.
private final class Fixtures {}
