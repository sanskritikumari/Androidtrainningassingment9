import XCTest
@testable import NetworkKit

/// URLProtocol stub: every request made through the test session is answered here, offline.
final class StubURLProtocol: URLProtocol {
    static var handler: ((URLRequest) throws -> (Int, [String: String], Data))?
    static var lastRequest: URLRequest?
    static var lastBody: Data?

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.lastRequest = request
        Self.lastBody = request.httpBody ?? request.httpBodyStream.map { stream in
            stream.open(); defer { stream.close() }
            var data = Data(); var buf = [UInt8](repeating: 0, count: 4096)
            while stream.hasBytesAvailable { let n = stream.read(&buf, maxLength: buf.count); if n <= 0 { break }; data.append(buf, count: n) }
            return data
        }
        do {
            let (code, headers, body) = try Self.handler!(request)
            let response = HTTPURLResponse(url: request.url!, statusCode: code, httpVersion: "HTTP/1.1", headerFields: headers)!
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: body)
            client?.urlProtocolDidFinishLoading(self)
        } catch {
            client?.urlProtocol(self, didFailWithError: error)
        }
    }

    override func stopLoading() {}
}

final class HTTPRequestTests: XCTestCase {
    private let base = URL(string: "https://example.test")!

    func testGet_buildsURLWithPathAndQuery() {
        let r = HTTPRequest.Builder(baseURL: base).get("posts").query("_limit", 3).query("q", "milk & bread").build()
        XCTAssertEqual(r.method, .get)
        XCTAssertEqual(r.url.path, "/posts")
        let items = URLComponents(url: r.url, resolvingAgainstBaseURL: false)!.queryItems!
        XCTAssertEqual(items, [URLQueryItem(name: "_limit", value: "3"), URLQueryItem(name: "q", value: "milk & bread")])
        XCTAssertEqual(r.headers, ["Accept": "application/json"])
        XCTAssertNil(r.body)
    }

    func testBuilder_isAValueType_soEachStepReturnsANewBuilder() {
        let b = HTTPRequest.Builder(baseURL: base).get("a")
        _ = b.header("X", "1")
        XCTAssertNil(b.build().headers["X"])
    }

    func testPost_encodesJSON_andSetsContentType() throws {
        let r = try HTTPRequest.Builder(baseURL: base).post("posts", json: NewPost(userId: 1, title: "T", body: "B")).build()
        XCTAssertEqual(r.method, .post)
        XCTAssertEqual(r.headers["Content-Type"], "application/json; charset=UTF-8")
        let obj = try JSONSerialization.jsonObject(with: r.body!) as! [String: Any]
        XCTAssertEqual(obj["title"] as? String, "T"); XCTAssertEqual(obj["userId"] as? Int, 1)
    }

    func testURLRequest_carriesMethodHeadersAndBody() throws {
        let r = try HTTPRequest.Builder(baseURL: base).post("posts", json: ["a": 1]).header("Authorization", "Bearer x").build().urlRequest
        XCTAssertEqual(r.httpMethod, "POST")
        XCTAssertEqual(r.value(forHTTPHeaderField: "Authorization"), "Bearer x")
        XCTAssertNotNil(r.httpBody)
    }

    func testResponse_isSuccessful_onlyFor2xx_andBodyText() {
        let req = HTTPRequest.Builder(baseURL: base).get("x").build()
        func resp(_ c: Int) -> HTTPResponse { HTTPResponse(request: req, statusCode: c, headers: [:], body: Data("hé".utf8), durationMs: 1) }
        XCTAssertEqual([199, 200, 201, 299, 300, 404, 500].map { resp($0).isSuccessful }, [false, true, true, true, false, false, false])
        XCTAssertEqual(resp(200).bodyText, "hé")
    }

    func testAPIError_descriptionsAndKinds() {
        let req = HTTPRequest.Builder(baseURL: base).get("posts/9").build()
        let r404 = HTTPResponse(request: req, statusCode: 404, headers: [:], body: Data(), durationMs: 1)
        XCTAssertEqual(APIError.http(r404).errorDescription, "HTTP 404 for GET https://example.test/posts/9")
        XCTAssertEqual(APIError.timeout.errorDescription, "The request timed out")
        XCTAssertEqual([APIError.timeout, .http(r404), .transport(URLError(.notConnectedToInternet)),
                        .decoding(URLError(.cannotParseResponse), r404)].map(\.kind), ["timeout", "http", "transport", "decoding"])
        XCTAssertTrue(APIError.transport(URLError(.notConnectedToInternet)).errorDescription!.hasPrefix("Network error: -1009"))
    }

    func testPrettyJSON_sortsKeys_andFallsBack() {
        XCTAssertEqual(prettyJSON(Data(#"{"b":1,"a":2}"#.utf8)), "{\n  \"a\" : 2,\n  \"b\" : 1\n}")
        XCTAssertEqual(prettyJSON(Data("not json".utf8)), "not json")
    }
}

final class NetworkClientTests: XCTestCase {
    private var api: JSONPlaceholderAPI!

    override func setUp() {
        super.setUp()
        let config = URLSessionConfiguration.ephemeral
        config.protocolClasses = [StubURLProtocol.self]
        api = JSONPlaceholderAPI(client: NetworkClient(session: URLSession(configuration: config)),
                                 baseURL: URL(string: "https://example.test")!)
        StubURLProtocol.handler = nil; StubURLProtocol.lastRequest = nil; StubURLProtocol.lastBody = nil
    }

    private func reply(_ code: Int, _ json: String) {
        StubURLProtocol.handler = { _ in (code, ["Content-Type": "application/json", "X-Test": "1"], Data(json.utf8)) }
    }

    func testPosts_sendsGETWithLimit_andDecodesTheList() async throws {
        reply(200, #"[{"userId":1,"id":1,"title":"a","body":"x"},{"userId":1,"id":2,"title":"b","body":"y"}]"#)
        let (posts, response) = try await api.posts(limit: 2)
        XCTAssertEqual(posts.map(\.id), [1, 2])
        XCTAssertEqual(response.statusCode, 200)
        XCTAssertEqual(response.headers["X-Test"], "1")
        XCTAssertEqual(StubURLProtocol.lastRequest?.httpMethod, "GET")
        XCTAssertEqual(StubURLProtocol.lastRequest?.url?.absoluteString, "https://example.test/posts?_limit=2")
        XCTAssertEqual(StubURLProtocol.lastRequest?.value(forHTTPHeaderField: "Accept"), "application/json")
    }

    func testPost_and_users_decodeObjectsAndNestedObjects() async throws {
        reply(200, #"{"userId":1,"id":7,"title":"t","body":"b"}"#)
        let (post, _) = try await api.post(id: 7)
        XCTAssertEqual(post, Post(id: 7, userId: 1, title: "t", body: "b"))
        XCTAssertEqual(StubURLProtocol.lastRequest?.url?.path, "/posts/7")

        reply(200, #"[{"id":1,"name":"Leanne","username":"Bret","email":"e","phone":"p","website":"w","address":{"street":"Kulas Light","suite":"x","city":"Gwenborough","zipcode":"92998"},"company":{"name":"Romaguera","catchPhrase":"Multi-layered","bs":"y"}}]"#)
        let (users, _) = try await api.users()
        XCTAssertEqual(users.first?.address.city, "Gwenborough")
        XCTAssertEqual(users.first?.company.name, "Romaguera")
    }

    func testCreatePost_sendsJSONBody() async throws {
        StubURLProtocol.handler = { _ in (201, [:], Data(#"{"userId":3,"id":101,"title":"Hi","body":"There"}"#.utf8)) }
        let (created, response) = try await api.createPost(NewPost(userId: 3, title: "Hi", body: "There"))
        XCTAssertEqual(created.id, 101)
        XCTAssertEqual(response.statusCode, 201)
        XCTAssertEqual(StubURLProtocol.lastRequest?.httpMethod, "POST")
        XCTAssertEqual(StubURLProtocol.lastRequest?.value(forHTTPHeaderField: "Content-Type"), "application/json; charset=UTF-8")
        let sent = try JSONSerialization.jsonObject(with: StubURLProtocol.lastBody!) as! [String: Any]
        XCTAssertEqual(sent["title"] as? String, "Hi"); XCTAssertEqual(sent["userId"] as? Int, 3)
    }

    func testNon2xx_throwsHTTPError_withTheResponse() async {
        reply(404, "{}")
        do { _ = try await api.post(id: 999); XCTFail("expected an error") }
        catch let APIError.http(r) { XCTAssertEqual(r.statusCode, 404) }
        catch { XCTFail("wrong error \(error)") }
    }

    func testWrongJSONShape_throwsDecodingError() async {
        reply(200, #"{"id":1}"#)
        do { _ = try await api.post(id: 1); XCTFail() }
        catch let error as APIError { XCTAssertEqual(error.kind, "decoding") }
        catch { XCTFail("wrong error \(error)") }
    }

    func testTimedOut_isMappedToTimeout() async {
        StubURLProtocol.handler = { _ in throw URLError(.timedOut) }
        do { _ = try await api.posts(); XCTFail() }
        catch let error as APIError { XCTAssertEqual(error.kind, "timeout") }
        catch { XCTFail("wrong error \(error)") }
    }

    func testOffline_isMappedToTransport_withTheURLErrorCode() async {
        StubURLProtocol.handler = { _ in throw URLError(.notConnectedToInternet) }
        do { _ = try await api.users(); XCTFail() }
        catch APIError.transport(let e) { XCTAssertEqual(e.code, .notConnectedToInternet) }
        catch { XCTFail("wrong error \(error)") }
    }

    func testDefaultSession_isEphemeral_noCache_15sTimeout() {
        let s = NetworkClient.makeDefaultSession()
        XCTAssertEqual(s.configuration.timeoutIntervalForRequest, 15)
        XCTAssertEqual(s.configuration.requestCachePolicy, .reloadIgnoringLocalCacheData)
    }
}
