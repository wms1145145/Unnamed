package unnamed.wms1145145.module.render;

import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;

public class AntiShuffleModule extends Module {
    public static AntiShuffleModule instance;
    public static final String OBFUSCATED = "§k";

    public AntiShuffleModule(int key) {
        super("AntiShuffle", Category.render, key);
        instance = this;
    }
}
