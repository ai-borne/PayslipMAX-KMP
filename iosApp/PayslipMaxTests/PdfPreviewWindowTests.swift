//
//  PdfPreviewWindowTests.swift
//  PayslipMaxTests
//
//  History > View Original fetches the PDF while Compose is closing the action sheet, so the preview is presented while Compose's
//  temporary window is still the key window, and goes with it when Compose drops that window. These tests open such a window, show the
//  preview, then drop the window the way Compose does. They need the real app process: the Kotlin/Native test process has no window scene.
//

import XCTest
import UIKit
import QuickLook
import composeApp
@testable import PayslipMax

@MainActor
final class PdfPreviewWindowTests: WindowTestCase {

    /// The preview on screen, wherever it was presented from: only a visible window counts.
    private var preview: QLPreviewController? {
        get throws {
            try scene.windows.filter { !$0.isHidden }.lazy.compactMap { $0.rootViewController?.presentedViewController as? QLPreviewController }.first
        }
    }

    private var filePath: String { NSTemporaryDirectory() + "PayslipMax-test.pdf" }
    private var closedPreviews: [String] = []

    /// As the Kotlin side does it: the copy is written first, and is its owner's to delete once the preview has closed.
    private func openPreview(_ name: String = "first") throws {
        let pdf = UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 200, height: 200)).pdfData { $0.beginPage() }
        try pdf.write(to: URL(fileURLWithPath: filePath))
        PdfPreviewPresenter.present(path: filePath) { self.closedPreviews.append(name) }
    }

    /// What QuickLook does when the user taps Done: it dismisses itself, then tells its delegate.
    private func closePreview() throws {
        let preview = try XCTUnwrap(try preview)
        preview.dismiss(animated: false)
        preview.delegate?.previewControllerDidDismiss?(preview)
    }

    override func tearDown() async throws {
        closeComposeLikeWindow()
        if try preview != nil { try closePreview() }
        try? FileManager.default.removeItem(atPath: filePath)
    }

    func test_thePreviewOutlivesTheComposeSheetItWasOpenedFrom() throws {
        try openComposeLikeWindow()

        try openPreview()
        try wait("the preview opens") { try preview != nil }
        closeComposeLikeWindow()
        RunLoop.current.run(until: Date().addingTimeInterval(1))

        XCTAssertNotNil(try preview, "closing the sheet the tap came from must not take the preview with it")
    }

    func test_thePreviewIsAboveAComposeSheetThatStaysOpen() throws {
        try openComposeLikeWindow()

        try openPreview()
        try wait("the preview opens") { try preview != nil }

        let window = try XCTUnwrap(try preview?.presentingViewController?.view.window)
        let compose = try XCTUnwrap(composeWindow)
        XCTAssertTrue(window === compose || window.windowLevel > compose.windowLevel, "a preview under an open sheet cannot be seen or used")
        try closePreview()
    }

    func test_closingThePreviewGivesThePrivateCopyBackOnceAndLeavesNoWindowOverTheApp() throws {
        let before = try openWindows
        try openPreview()
        try wait("the preview opens") { try preview != nil }
        XCTAssertEqual(closedPreviews, [], "the preview reads the file while it is open")

        try closePreview()

        XCTAssertEqual(closedPreviews, ["first"], "told once, the owner deletes the payslip's copy")
        try wait("no window is left over the app") { try openWindows == before }
        let key = try XCTUnwrap(try scene.windows.first(where: \.isKeyWindow), "the app can take input again")
        XCTAssertEqual(key.windowLevel, .normal, "the app's own window is key again")
    }

    /// A second tap on View Original before the first preview is up opens two; each has a copy of its own, and only the closed one may go.
    func test_closingOnePreviewGivesBackOnlyItsOwnCopy() throws {
        try openPreview("first")
        try openPreview("second")
        try wait("both previews open") { try openPreviews().count == 2 }

        for preview in try openPreviews() {
            let before = closedPreviews.count
            preview.dismiss(animated: false)
            preview.delegate?.previewControllerDidDismiss?(preview)
            XCTAssertEqual(closedPreviews.count, before + 1)
        }

        XCTAssertEqual(closedPreviews.sorted(), ["first", "second"])
    }

    private func openPreviews() throws -> [QLPreviewController] {
        try scene.windows.filter { !$0.isHidden }.compactMap { $0.rootViewController?.presentedViewController as? QLPreviewController }
    }
}
