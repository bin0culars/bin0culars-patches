package app.bin0culars.extension.reddit;

import android.app.AlertDialog;
import android.content.Context;
import android.util.Log;

import java.util.List;

import app.bin0culars.extension.reddit.AppLooks.AppLook;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

@SuppressWarnings("unused")
public final class AppLookRow implements BinocularsMods.CustomRow {

    private static final String TAG = "bin0culars";

    public AppLookRow() {
    }

    @Override
    public String getSummary(Context context) {
        if (context == null) {
            return "";
        }
        AppLook current = AppLooks.current();
        return current != null
                ? current.getName(context)
                : BinocularsMods.getString(context, "bin0culars_app_look_custom");
    }

    @Override
    public void open(Context context, Runnable onChanged) {
        if (context == null) {
            return;
        }
        try {
            List<AppLook> looks = AppLooks.availableLooks();
            CharSequence[] labels = new CharSequence[looks.size()];
            AppLook current = AppLooks.current();
            int checked = -1;
            for (int i = 0; i < looks.size(); i++) {
                AppLook look = looks.get(i);
                labels[i] = look.getName(context);
                if (current != null && current.id.equals(look.id)) {
                    checked = i;
                }
            }
            new AlertDialog.Builder(context)
                    .setTitle(BinocularsMods.getString(context, "bin0culars_app_look_title"))
                    .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                        dialog.dismiss();
                        if (which >= 0 && which < looks.size()) {
                            AppLookSheet.show(context, looks.get(which));
                        }
                    })
                    .show();
        } catch (Exception ex) {
            Log.e(TAG, "AppLookRow.open failure", ex);
        }
    }
}
