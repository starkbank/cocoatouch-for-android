package UIKit.android

import androidx.core.content.FileProvider


// The FileProvider the share sheet serves its files with (declared in this library's manifest), a
// class of its own so it does not clash with a FileProvider the app declares.
class ShareFileProvider : FileProvider()
