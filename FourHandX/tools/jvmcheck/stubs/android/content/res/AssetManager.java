package android.content.res;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Заглушка AssetManager: читает файлы из каталога app/src/main/assets. */
public class AssetManager {
    private final File root;
    public AssetManager(File root) { this.root = root; }
    public InputStream open(String path) throws IOException { return new FileInputStream(new File(root, path)); }
    public String[] list(String path) throws IOException {
        String[] r = new File(root, path).list();
        return r == null ? new String[0] : r;
    }
}
