import Foundation

struct ApiEnvelope<T: Decodable>: Decodable {
    let code: Int
    let message: String
    let data: T?
}

struct LoginResponse: Decodable {
    let accessToken: String?
    let mfaRequired: Bool?
    let mfaSetupRequired: Bool?
    let mfaToken: String?
}

struct FileView: Decodable, Identifiable {
    let id: Int64
    let name: String
    let size: Int64?
    let mimeType: String?
    let updatedAt: String?
}

struct PageResponse<T: Decodable>: Decodable {
    let items: [T]
}

actor APIClient {
    static let shared = APIClient()

    private var baseURL = URL(string: "http://127.0.0.1:20020/api/v1")!
    private var token: String?

    func configure(server: String) {
        let trimmed = server.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if let url = URL(string: trimmed.hasSuffix("/api/v1") ? trimmed : trimmed + "/api/v1") {
            baseURL = url
        }
    }

    func login(username: String, password: String) async throws -> LoginResponse {
        var request = URLRequest(url: baseURL.appendingPathComponent("auth/login"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(["username": username, "password": password])
        let (data, _) = try await URLSession.shared.data(for: request)
        let envelope = try JSONDecoder().decode(ApiEnvelope<LoginResponse>.self, from: data)
        guard envelope.code == 0, let payload = envelope.data else {
            throw NSError(domain: "CloudLith", code: envelope.code, userInfo: [NSLocalizedDescriptionKey: envelope.message])
        }
        token = payload.accessToken
        return payload
    }

    func files(folderId: Int64 = 0) async throws -> [FileView] {
        var components = URLComponents(url: baseURL.appendingPathComponent("files"), resolvingAgainstBaseURL: false)!
        components.queryItems = [
            URLQueryItem(name: "folderId", value: String(folderId)),
            URLQueryItem(name: "page", value: "1"),
            URLQueryItem(name: "size", value: "50"),
        ]
        var request = URLRequest(url: components.url!)
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        let (data, _) = try await URLSession.shared.data(for: request)
        let envelope = try JSONDecoder().decode(ApiEnvelope<PageResponse<FileView>>.self, from: data)
        guard envelope.code == 0, let payload = envelope.data else {
            throw NSError(domain: "CloudLith", code: envelope.code, userInfo: [NSLocalizedDescriptionKey: envelope.message])
        }
        return payload.items
    }

    func thumbnailURL(fileId: Int64, size: Int = 256) -> URL {
        baseURL.appendingPathComponent("files/\(fileId)/thumbnail?size=\(size)")
    }
}
