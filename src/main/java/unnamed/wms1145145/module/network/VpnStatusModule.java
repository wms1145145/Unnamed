package unnamed.wms1145145.module.network;

import unnamed.wms1145145.client.Chat;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;

public class VpnStatusModule extends Module {
    public VpnStatusModule(int key) {
        super("VPN Status", Category.network, key);
    }

    @Override
    public boolean canBeEnabled() {
        Chat.moduleMessage(this, "&cThere was an error, try relaunching.");
        return false;
    }
}
