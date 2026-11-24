# UINib and Selector find classes, outlets and actions by name through reflection.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses
-keep @interface UIKit.IBOutlet
-keep @interface UIKit.IBAction
-keep @interface UIKit.IBInspectable
-keep @interface UIKit.IBDesignable
-keep class * extends UIKit.UIResponder { *; }
-keep class * extends UIKit.UIGestureRecognizer { *; }
-keepclassmembers class * {
    @UIKit.IBOutlet *;
    @UIKit.IBAction *;
}
