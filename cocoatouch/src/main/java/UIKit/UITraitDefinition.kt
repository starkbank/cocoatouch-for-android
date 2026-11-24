package UIKit

import Foundation.*


// A trait a view controller can ask to hear about (registerForTraitChanges). Swift names one by its
// type (`UITraitSceneCaptureState.self`); here that is `UITraitSceneCaptureState::class`.
interface UITraitDefinition


// Whether the scene is being recorded or mirrored: UIScreen.isCaptured on Android.
class UITraitSceneCaptureState : UITraitDefinition


// What registerForTraitChanges hands back. The registration lasts as long as its view controller.
class UITraitChangeRegistration internal constructor()
