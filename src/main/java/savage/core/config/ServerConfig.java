package savage.core.config;

public class ServerConfig {
    public Identity identity = new Identity();
    public Database database = new Database();
    public Redis redis = new Redis();

    public static class Identity {
        public String server_id = "survival-1";
        public String address = "localhost:25565";
    }

    public static class Database {
        public String host = "localhost";
        public int port = 3306;
        public String database = "savs_network";
        public String username = "root";
        public String password = "password";
        public String pool_name = "SavsCorePool";
        public int maximum_pool_size = 10;
        
        public String getJdbcUrl() {
            return "jdbc:mariadb://" + host + ":" + port + "/" + database;
        }
    }

    public static class Redis {
        public String host = "localhost";
        public int port = 6379;
        public String password = "";
        public int database = 0;

        public io.lettuce.core.RedisURI toLettuceUri() {
            io.lettuce.core.RedisURI.Builder builder = io.lettuce.core.RedisURI.Builder.redis(host, port)
                    .withDatabase(database);
            if (password != null && !password.isEmpty()) {
                builder.withPassword(password.toCharArray());
            }
            return builder.build();
        }
    }
}
