//
//  OpenWindowsTests.swift
//  PayslipMaxTests
//
//  The share sheet and PDF preview tests check that no window is left over the app. iOS makes a window of its own for the keyboard, when
//  its keyboard service says so, and keeps it until the app ends. Counted as one of the app's, it failed those tests on a busy Mac.
//

import XCTest
import UIKit

@MainActor
final class OpenWindowsTests: WindowTestCase {

    override func tearDown() async throws {
        closeComposeLikeWindow()
    }

    func test_theWindowIOSKeepsForTheKeyboardIsNotOneLeftOverTheApp() throws {
        let before = try openWindows
        try openComposeLikeWindow()
        let field = UITextField()
        composeWindow?.rootViewController?.view.addSubview(field)
        field.becomeFirstResponder()
        try wait("iOS makes its keyboard window") { try scene.windows.contains { !$0.isHidden && !before.contains($0) && $0 !== composeWindow } }

        field.resignFirstResponder()
        closeComposeLikeWindow()

        XCTAssertGreaterThan(try scene.windows.filter { !$0.isHidden }.count, before.count, "iOS keeps its window, or this test proves nothing")
        XCTAssertEqual(try openWindows, before)
    }

    func test_aWindowLeftOverTheAppIsFound() throws {
        let before = try openWindows

        try openComposeLikeWindow()

        XCTAssertEqual(try openWindows, before + [try XCTUnwrap(composeWindow)], "an invisible window over the app takes every tap")
    }
}
