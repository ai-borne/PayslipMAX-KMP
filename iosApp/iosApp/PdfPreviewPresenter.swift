import UIKit
import QuickLook
import composeApp

class PDFPreviewItem: NSObject, QLPreviewItem {
    var previewItemURL: URL?
    var previewItemTitle: String?

    init(url: URL, title: String) {
        self.previewItemURL = url
        self.previewItemTitle = title
    }
}

class PDFPreviewDataSource: NSObject, QLPreviewControllerDataSource {
    let item: QLPreviewItem

    init(item: QLPreviewItem) {
        self.item = item
    }

    func numberOfPreviewItems(in controller: QLPreviewController) -> Int {
        return 1
    }

    func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
        return item
    }
}

private enum PreviewKeys {
    static var dataSource: UInt8 = 0
    static var session: UInt8 = 1
}

/// Lives as long as the preview is up: QuickLook holds its delegate weakly, and the window and the private temp copy of the PDF
/// must be let go of exactly once, when the user closes the preview.
final class PdfPreviewSession: NSObject, QLPreviewControllerDelegate {
    private let ownWindow: OwnWindow
    private let fileURL: URL

    init(ownWindow: OwnWindow, fileURL: URL) {
        self.ownWindow = ownWindow
        self.fileURL = fileURL
    }

    func previewControllerDidDismiss(_ controller: QLPreviewController) {
        ownWindow.close()
        try? FileManager.default.removeItem(at: fileURL)
    }
}

/// Opens a payslip's original PDF in QuickLook. History > View Original reaches this the moment its Compose sheet starts to close, so the
/// preview gets a window of its own (the one `IosSharePresenter` uses), never the key window, which is Compose's and goes with its sheet.
enum PdfPreviewPresenter {
    static func present(bytes: KotlinByteArray, name: String) {
        guard let ownWindow = OwnWindowKt.openOwnWindow() else { return }
        // Only the last path component: the name can come from a restored backup, and must not reach outside the temporary folder.
        let safeName = URL(fileURLWithPath: name).lastPathComponent
        let tempURL = FileManager.default.temporaryDirectory.appendingPathComponent(safeName.isEmpty ? "payslip.pdf" : safeName)
        var data = Data(count: Int(bytes.size))
        for i in 0..<Int(bytes.size) {
            data[i] = UInt8(bitPattern: bytes.get(index: Int32(i)))
        }
        do {
            try data.write(to: tempURL)
        } catch {
            ownWindow.close()
            print("Error opening PDF")
            return
        }
        let previewVC = QLPreviewController()
        let dataSource = PDFPreviewDataSource(item: PDFPreviewItem(url: tempURL, title: safeName))
        let session = PdfPreviewSession(ownWindow: ownWindow, fileURL: tempURL)
        objc_setAssociatedObject(previewVC, &PreviewKeys.dataSource, dataSource, .OBJC_ASSOCIATION_RETAIN_NONATOMIC)
        objc_setAssociatedObject(previewVC, &PreviewKeys.session, session, .OBJC_ASSOCIATION_RETAIN_NONATOMIC)
        previewVC.dataSource = dataSource
        previewVC.delegate = session
        previewVC.modalPresentationStyle = .overFullScreen
        ownWindow.present(controller: previewVC)
    }
}
