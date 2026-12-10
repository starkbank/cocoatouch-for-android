package UIKit

import Foundation.*


interface UISceneDelegate {

    fun scene(scene: UIScene, willConnectTo: UISceneSession, options: UIScene.ConnectionOptions) {}

    fun sceneDidDisconnect(scene: UIScene) {}

    fun scene(scene: UIScene, openURLContexts: Set<UIOpenURLContext>) {}

    fun scene(scene: UIScene, `continue`: NSUserActivity) {}

    fun sceneDidBecomeActive(scene: UIScene) {}

    fun sceneWillResignActive(scene: UIScene) {}

    fun sceneWillEnterForeground(scene: UIScene) {}

    fun sceneDidEnterBackground(scene: UIScene) {}
}
