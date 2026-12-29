package dev.kotik.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.Xml;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/** Reads installed icon packs in the common format: appfilter.xml maps a component to a drawable of the pack. */
final class IconPack {
    private static final String[] ACTIONS = {"org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme"};
    private final Resources res;
    private final String pkg;
    private final Map<String, String> map = new HashMap<>();

    private IconPack(Resources r, String p) { res = r; pkg = p; }

    /** Package name to label of every installed pack. */
    static Map<String, String> installed(PackageManager pm) {
        Map<String, String> l = new TreeMap<>();
        for (String a : ACTIONS)
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(a), 0))
                l.put(r.activityInfo.packageName, r.activityInfo.applicationInfo.loadLabel(pm).toString());
        return l;
    }

    static IconPack load(Context c, String pkg) {
        if (pkg == null) return null;
        try {
            Resources r = c.getPackageManager().getResourcesForApplication(pkg);
            IconPack p = new IconPack(r, pkg);
            int id = r.getIdentifier("appfilter", "xml", pkg);
            if (id != 0) p.read(r.getXml(id));
            else try (InputStream in = r.getAssets().open("appfilter.xml")) {
                XmlPullParser x = Xml.newPullParser();
                x.setInput(in, null);
                p.read(x);
            }
            return p.map.isEmpty() ? null : p;
        } catch (PackageManager.NameNotFoundException | IOException | XmlPullParserException | Resources.NotFoundException e) {
            Log.w("KotikTv", "icon pack " + pkg + ": " + e);
            return null;
        }
    }

    private void read(XmlPullParser x) throws IOException, XmlPullParserException {
        for (int t = x.getEventType(); t != XmlPullParser.END_DOCUMENT; t = x.next()) {
            if (t != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
            String k = key(x.getAttributeValue(null, "component")), d = x.getAttributeValue(null, "drawable");
            if (k != null && d != null) map.putIfAbsent(k, d);
        }
    }

    /** "ComponentInfo{pkg/cls}" to a flat component name; null for anything else. */
    static String key(String s) {
        if (s == null || !s.startsWith("ComponentInfo{") || !s.endsWith("}")) return null;
        ComponentName c = ComponentName.unflattenFromString(s.substring(14, s.length() - 1));
        return c == null ? null : c.flattenToString();
    }

    Drawable icon(ComponentName c) {
        String d = map.get(c.flattenToString());
        int id = d == null ? 0 : res.getIdentifier(d, "drawable", pkg);
        try { return id == 0 ? null : res.getDrawable(id, null); } catch (Resources.NotFoundException e) { return null; }
    }
}
