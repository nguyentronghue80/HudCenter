package com.hudswitch.test;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The two app lists: the short one that projects an app to the HUD, and the full one that fills it. */
final class Picker {
    private static AlertDialog open;

    /** Lists the chosen apps (all of them if none are chosen); tapping one projects it to the HUD. */
    static void show(Context base, boolean overlay) {
        if (open != null && open.isShowing()) return;
        Context c = themed(base);
        Hud hud = Hud.get(c);
        List<ResolveInfo> all = installed(c), apps = new ArrayList<>();
        for (ResolveInfo r : all) if (hud.isListed(component(r))) apps.add(r);
        boolean filtered = !apps.isEmpty();
        List<ResolveInfo> shown = filtered ? apps : all;
        AlertDialog.Builder b = new AlertDialog.Builder(c)
                .setTitle(filtered ? "Chiếu app nào lên HUD?" : "Chiếu app nào lên HUD? (rút gọn danh sách trong Cài đặt)")
                .setAdapter(new Rows(c, android.R.layout.simple_list_item_1, shown, 88, 52, 22),
                        (dlg, n) -> hud.extend(component(shown.get(n))))
                .setNegativeButton("Đóng", null);
        if (overlay) b.setNeutralButton("Mở cài đặt hiển thị", (dlg, n) -> hud.openController());
        if (overlay && hud.isExtend()) b.setPositiveButton("Home trên xe", (dlg, n) -> hud.homeOnCar());
        present(b.create(), overlay);
    }

    /** Settings: tick the apps that the short list should contain. Each tap is saved at once. */
    static void chooseDefault(Context base) {
        if (open != null && open.isShowing()) return;
        Context c = themed(base);
        Hud hud = Hud.get(c);
        List<ResolveInfo> all = installed(c);
        present(new AlertDialog.Builder(c)
                .setTitle("Ứng dụng dự phòng khi không mở được ứng dụng gần nhất")
                .setAdapter(new Rows(c, android.R.layout.simple_list_item_1, all, 76, 48, 20),
                        (dlg, n) -> hud.setDefault(component(all.get(n))))
                .setNeutralButton("Bỏ chọn", (dlg, n) -> hud.setDefault(null))
                .setNegativeButton("Đóng", null).create(), false);
    }

    static void choose(Context base) {
        if (open != null && open.isShowing()) return;
        Context c = themed(base);
        Hud hud = Hud.get(c);
        List<ResolveInfo> all = installed(c);
        AlertDialog d = new AlertDialog.Builder(c).setTitle("App nào có trong danh sách chọn nhanh?")
                .setAdapter(new Rows(c, android.R.layout.simple_list_item_multiple_choice, all, 72, 44, 20), null)
                .setPositiveButton("Xong", null)
                .setNeutralButton("Bỏ chọn hết", (dlg, n) -> hud.clearListed()).create();
        ListView list = d.getListView();
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        list.setOnItemClickListener((p, v, n, id) -> hud.setListed(component(all.get(n)), list.isItemChecked(n)));
        present(d, false);
        for (int i = 0; i < all.size(); i++) list.setItemChecked(i, hud.isListed(component(all.get(i))));
    }

    static void close() { if (open != null) open.dismiss(); }

    private static Context themed(Context base) {
        return new ContextThemeWrapper(base, android.R.style.Theme_Material_Dialog_Alert);
    }

    private static void present(AlertDialog d, boolean overlay) {
        open = d;
        if (overlay) d.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        d.setOnDismissListener(x -> open = null);
        ListView list = d.getListView();
        list.setDivider(new ColorDrawable(Color.argb(60, 255, 255, 255)));
        list.setDividerHeight(Math.max(1, Math.round(d.getContext().getResources().getDisplayMetrics().density)));
        d.show();
    }

    private static List<ResolveInfo> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (!r.activityInfo.packageName.equals(c.getPackageName())) apps.add(r);
        apps.sort(new ResolveInfo.DisplayNameComparator(pm));
        return apps;
    }

    private static String component(ResolveInfo r) {
        return new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString();
    }

    /** Icon and name, in rows tall enough to hit while seated in a car. */
    private static final class Rows extends ArrayAdapter<ResolveInfo> {
        private final PackageManager pm;
        private final int height, icon, gap, sp;

        Rows(Context c, int layout, List<ResolveInfo> apps, int heightDp, int iconDp, int sp) {
            super(c, layout, apps);
            pm = c.getPackageManager();
            float density = c.getResources().getDisplayMetrics().density;
            height = Math.round(heightDp * density);
            icon = Math.round(iconDp * density);
            gap = Math.round(20 * density);
            this.sp = sp;
        }

        @Override public View getView(int pos, View old, ViewGroup parent) {
            TextView t = (TextView) super.getView(pos, old, parent);
            ResolveInfo r = getItem(pos);
            t.setText(r.loadLabel(pm));
            t.setTextSize(sp);
            t.setMinHeight(height);
            Drawable d = r.loadIcon(pm);
            d.setBounds(0, 0, icon, icon);
            t.setCompoundDrawables(d, null, null, null);
            t.setCompoundDrawablePadding(gap);
            return t;
        }
    }
}
