package android.content;

/** Заглушка android.content.Context для проверки на JVM: только каталоги и ассеты. */
public class Context {
    private final java.io.File files, cache, assets;
    public Context(java.io.File files, java.io.File cache, java.io.File assets) { this.files = files; this.cache = cache; this.assets = assets; }
    public java.io.File getFilesDir() { return files; }
    public java.io.File getCacheDir() { return cache; }
    public android.content.res.AssetManager getAssets() { return new android.content.res.AssetManager(assets); }
}
