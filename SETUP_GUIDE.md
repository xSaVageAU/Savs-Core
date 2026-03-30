# Savs Core — Remote Infrastructure Setup (MariaDB & Redis)

This guide walks you through configuring MariaDB and Redis on a remote server (VM or LXC on Proxmox) to work with the **Savs Core** framework.

---

## 1. MariaDB (Database)

### Install & Start
```bash
sudo apt update && sudo apt install mariadb-server -y
sudo systemctl start mariadb
sudo systemctl enable mariadb
```

### Security Wizard Walkthrough
Run this to secure the installation:
```bash
sudo mariadb-secure-installation
```
Follow these prompts:

1. **Enter current password for root**:
   Press **Enter** (default is empty).
2. **Switch to unix_socket authentication? [Y/n]**:
   Press **n**.
3. **Change the root password? [Y/n]**:
   Press **Y** and set a password (e.g., `password`).
4. **Remove anonymous users? [Y/n]**:
   Press **Y**.
5. **Disallow root login remotely? [Y/n]**:
   Press **Y**.
6. **Remove test database and access to it? [Y/n]**:
   Press **Y**.
7. **Reload privilege tables now? [Y/n]**:
   Press **Y**.

### Enable Remote Access (CRITICAL)
By default, MariaDB only listens to the server itself (`127.0.0.1`).
1. Open the config file:
   ```bash
   sudo nano /etc/mysql/mariadb.conf.d/50-server.cnf
   ```
2. Find the line `bind-address = 127.0.0.1` and change it to:
   ```ini
   bind-address = 0.0.0.0
   ```
3. Save (Ctrl+O) and Exit (Ctrl+X).
4. Restart MariaDB:
   ```bash
   sudo systemctl restart mariadb
   ```

### Create Database & Remote User
Log in: `sudo mariadb -u root -p`
```sql
-- Replace 'password' with a strong password
CREATE DATABASE IF NOT EXISTS savs_network;
CREATE USER IF NOT EXISTS 'savs'@'%' IDENTIFIED BY 'password';
GRANT ALL PRIVILEGES ON savs_network.* TO 'savs'@'%';
FLUSH PRIVILEGES;
EXIT;
```

### Firewall (UFW)
Open the database port: `sudo ufw allow 3306/tcp`

---

## 2. Redis (Message Bus)

### Install & Start
```bash
sudo apt install redis-server -y
sudo systemctl start redis
sudo systemctl enable redis
```

### Enable Remote Access & Security (CRITICAL)
Redis is extremely vulnerable if left open without a password.
1. Open the config file:
   ```bash
   sudo nano /etc/redis/redis.conf
   ```
2. Change `bind 127.0.0.1` to:
   ```ini
   bind 0.0.0.0
   ```
3. Find `protected-mode yes` and change it to:
   ```ini
   protected-mode no
   ```
4. Find `# requirepass foobared`, uncomment it and set a strong password:
   ```ini
   requirepass your_strong_redis_password
   ```
5. Save and Exit.
6. Restart Redis:
   ```bash
   sudo systemctl restart redis
   ```

### Firewall (UFW)
Open the redis port: `sudo ufw allow 6379/tcp`

---

## 3. Savs Core Configuration
On your Minecraft server(s), update the `config/savs-core.yml` file to point to your new VM/LXC IP address.

```yaml
# Unique identity of THIS server node
identity:
  server_id: "survival-1"

database:
  host: "192.168.1.50" # Your Remote Server IP
  port: 3306
  database: "savs_network"
  username: "savs"
  password: "password"
  pool_name: "SavsCorePool"

redis:
  host: "192.168.1.50" # Your Remote Server IP
  port: 6379
  password: "your_strong_redis_password"
  database: 0
```

---

## Troubleshooting Remote Connections

1. **Ping Test**: From your Windows PC or Minecraft server, check if you can reach the IP: `ping 192.168.1.50`
2. **Telnet Check**: Check if the ports are actually open:
   - `telnet 192.168.1.50 3306`
   - `telnet 192.168.1.50 6379`
3. **Proxmox Firewalls**: If you are using Proxmox, ensure the **Datacenter -> Firewall** and the **VM -> Firewall** settings aren't blocking these ports.
4. **LXC Users**: If using an LXC container, ensure it is not "Unprivileged" if you run into service startup errors, though standard setups usually work fine.
