package io.pznet.wrench;

import java.util.concurrent.*;

public final class PromptTest {
    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        var checks = new CountDownLatch(2);
        WrenchPermissions.onFirstMenu("1.0.0", checks::countDown);
        WrenchPermissions.shouldYield();
        require(checks.getCount() == 2);
        WrenchInfo.setHost("1.0.0", "test");
        WrenchPermissions.shouldYield();
        WrenchPermissions.shouldYield();
        require(!checks.await(300, TimeUnit.MILLISECONDS) && checks.getCount() == 1);
        var download = new CountDownLatch(1);
        WrenchPermissions.offerUpdate("1.0.0", "1.1.0", 2048, download::countDown);
        WrenchPermissions.clear();
        require(WrenchPermissions.shouldYield());
        WrenchPermissions.answer(WrenchPermissions.next(), false);
        require(!download.await(200, TimeUnit.MILLISECONDS) && !WrenchPermissions.shouldYield());
        WrenchPermissions.offerUpdate("1.0.0", "1.1.0", 2048, download::countDown);
        WrenchPermissions.answer(WrenchPermissions.next(), true);
        require(download.await(5, TimeUnit.SECONDS));
        WrenchPermissions.updateFinished("1.1.0", () -> { throw new AssertionError("Restart without consent"); });
        WrenchPermissions.answer(WrenchPermissions.next(), false);
        WrenchPermissions.updateFinished("1.1.0", () -> false);
        WrenchPermissions.answer(WrenchPermissions.next(), true);
        require(WrenchPermissions.next().name().equals("Restart manually"));
        System.out.println("PASS once per process, consent, decline and failed relaunch");
    }
}
