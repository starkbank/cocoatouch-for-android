# Symbols

Stand-ins for the SF Symbols the app names (`UIImage(systemName:)` and `catalog="system"` in a xib). Apple's symbols cannot be shipped on Android, so each file here is the closest glyph of Google's Material Symbols (Rounded), under the Apache License 2.0, saved under the SF Symbol's name.

A name with no file here gives no image, as an unknown symbol does on iOS.

`arrow.up` is `arrow.down` mirrored; `lock.fill` and `person` are the drawings of `lock` and `person.fill`, the closest ones here. `faceid`, `touchid` and `opticid` have no file: Android's biometrics have no such names, so the app never asks for them (`Biometrics.name` is empty).
