package unnamed.wms1145145.module.render;

import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;

public class NoCameraClipModule extends Module {
    public static NoCameraClipModule instance;

    public NoCameraClipModule(int key) {
        super("NoCameraClip", Category.render, key);
        instance = this;
    }
}
