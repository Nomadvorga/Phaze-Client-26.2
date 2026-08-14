package vorga.phazeclient.gui26.mainmenu;

import vorga.phazeclient.gui26.remote.RemoteRulesService;

/** Main-menu view of the shared remote-rules heartbeat. */
final class MenuOnlineCounter {
    private MenuOnlineCounter() { }

    static void start() {
        RemoteRulesService.getInstance().start();
    }

    static String text() {
        return RemoteRulesService.getInstance().onlineText();
    }
}
