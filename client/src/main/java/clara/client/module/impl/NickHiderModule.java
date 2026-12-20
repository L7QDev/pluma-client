package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.ModeSetting;

/**
 * Privacy mode that masks your username inside Clara Client menus and session panels.
 */
public final class NickHiderModule extends Module {
    private final ModeSetting alias = addSetting(
            new ModeSetting("alias", "Apelido oculto", "PlumaPlayer", "PlumaPlayer", "Jogador", "Streamer", "Anon"));

    public NickHiderModule() {
        super("nick_hider", "NickHider", "Oculta seu apelido real nos menus e painéis do cliente.", Category.VISUAL, false);
    }

    public String filterUsername(String realName) {
        return isEnabled() ? alias.get() : realName;
    }
}
