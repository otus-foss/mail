import Foundation
@testable import PushSupport
import XCTest

final class WebPushCryptoTests: XCTestCase {
    private func decoded(_ value: String) throws -> Data {
        let base64 = value.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        return try XCTUnwrap(Data(base64Encoded: base64 + String(repeating: "=", count: (4 - base64.count % 4) % 4)))
    }

    /// RFC 8291's interoperability vector (section 5 and appendix A), or another `body` sealed
    /// under the same keys and salt.
    private func example(
        body: String = "8pfeW0KbunFT06SuDKoJH9Ql87S1QUrdirN6GcG7sFz1y1sqLgVi1VhjVkHsUoEsbI_0LpXMuGvnzQ"
    ) throws -> (WebPushKey, Data) {
        let key = try WebPushKey(
            privateKey: decoded("q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94"),
            auth: decoded("BTBZMqHH6r4Tts7J_aSIgg")
        )
        let header = try decoded(
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"
        )
        return try (key, header + decoded(body))
    }

    func testRFC8291Vector() throws {
        let (key, body) = try example()
        XCTAssertEqual(
            try String(data: key.decrypt(body), encoding: .utf8),
            "When I grow up, I want to be a watermelon"
        )
    }

    func testTamperingAndWrongKeyAreRejected() throws {
        let (key, original) = try example()
        var changed = original
        changed[changed.count - 1] ^= 1
        XCTAssertThrowsError(try key.decrypt(changed))
        XCTAssertThrowsError(try WebPushKey.create().decrypt(original))
        XCTAssertThrowsError(try key.decrypt(Data(original.prefix(40))))
    }

    func testOnlyAStateChangeCountsAsVerified() throws {
        // {"@type":"StateChange","changed":{}}, sealed like the RFC's message.
        let sealed = "3t37QRui_zQbnoD6GK5AfPVk6rK-F0aLhvt5Eoa_9AmuxEMlQVUmGg30U1xxu2kHYU-sgLw"
        let (key, stateChange) = try example(body: sealed)
        XCTAssertTrue(key.isStateChange(stateChange))
        var changed = stateChange
        changed[changed.count - 1] ^= 1
        XCTAssertFalse(key.isStateChange(changed))
        XCTAssertFalse(WebPushKey.create().isStateChange(stateChange))
        let (_, watermelon) = try example()
        XCTAssertFalse(key.isStateChange(watermelon))
    }

    func testExportContainsOnlyPublicKeyAndAuthSecret() throws {
        let key = WebPushKey.create()
        let exported = try JSONDecoder().decode([String: String].self, from: Data(key.subscription().utf8))
        XCTAssertEqual(Set(exported.keys), ["p256dh", "auth"])
        XCTAssertEqual(try decoded(XCTUnwrap(exported["p256dh"])).count, 65)
        XCTAssertEqual(try decoded(XCTUnwrap(exported["auth"])).count, 16)
    }
}
