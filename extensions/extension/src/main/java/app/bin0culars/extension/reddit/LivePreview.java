package app.bin0culars.extension.reddit;

public interface LivePreview {
    void refresh();

    default void onSettingChanged(String key) {
    }
}
