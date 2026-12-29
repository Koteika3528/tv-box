package dev.kotik.tv;

import android.hardware.input.IInputManager;
import android.hardware.input.InputDeviceIdentifier;
import android.os.IBinder;
import android.os.ServiceManager;
import android.view.InputDevice;

/** Run by update.sh and tvkeys as root: every full keyboard gets two layouts, English and Russian; Ctrl+Space switches between them. */
public final class Kb {
    private static final String P = "com.android.inputdevices/com.android.inputdevices.InputDeviceReceiver/keyboard_layout_";

    public static void main(String[] a) throws Exception {
        if (a.length > 0 && a[0].equals("hide")) { // see src/tvkeys
            call(com.android.internal.view.IInputMethodManager.Stub.asInterface(ServiceManager.getService("input_method")), "hideSoftInputFromServerForTest");
            return;
        }
        Object m = IInputManager.Stub.asInterface(ServiceManager.getService("input"));
        for (int id : (int[]) call(m, "getInputDeviceIds")) {
            InputDevice d = (InputDevice) call(m, "getInputDevice", id);
            if (d == null || d.isVirtual() || !d.isFullKeyboard()) continue;
            InputDeviceIdentifier i = d.getIdentifier();
            if (call(m, "getCurrentKeyboardLayoutForInputDevice", i) != null) continue;
            call(m, "addKeyboardLayoutForInputDevice", i, P + "english_us");
            call(m, "addKeyboardLayoutForInputDevice", i, P + "russian");
            call(m, "setCurrentKeyboardLayoutForInputDevice", i, P + "english_us");
            System.out.println("layouts: " + d.getName());
        }
    }

    private static Object call(Object o, String n, Object... a) throws Exception {
        for (java.lang.reflect.Method m : o.getClass().getMethods())
            if (m.getName().equals(n) && m.getParameterCount() == a.length) return m.invoke(o, a);
        throw new NoSuchMethodException(n);
    }
}
