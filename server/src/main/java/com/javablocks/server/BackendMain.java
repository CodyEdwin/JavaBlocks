package com.javablocks.server;

import com.javablocks.marketplace.Database;

/** Executable entry point for the local JavaBlocks backend REST API and game server tooling. */
public final class BackendMain {
    private BackendMain() {
    }

    public static void main(String[] args) throws Exception {
        int port = 8080;
        if (args.length > 0) port = Integer.parseInt(args[0]);
        String dbPath = args.length > 1 ? args[1] : "data/javablocks";
        Database db = Database.file(dbPath);
        ApiServer server = new ApiServer(db);
        DemoData.seed(server);
        server.start(port);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        System.out.println("JavaBlocks backend listening on http://127.0.0.1:" + server.port());
        System.out.println("Database: H2 file " + dbPath);
        System.out.println("Demo accounts (password " + DemoData.DEMO_PASSWORD + "): " + String.join(", ", DemoData.demoUsernames()));
        System.out.println("Health: GET /api/health | Listings: GET /api/marketplace/listings");
        Thread.currentThread().join();
    }
}
