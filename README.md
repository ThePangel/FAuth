# FAuth

**FAuth** (Friend Auth) is a server-side Minecraft mod/plugin that secures a server for you and your friends **no client-side mod is required!!**

It adds an invite-code verification and login screen during the configuration phase to keep you and your friends server safe from unwanted intrusion. Supports Premium and cracked clients without extra dependencies, and Bedrock players through Geyser + Floodgate.

<div align="center">
  <img src="/fabric/src/main/resources/assets/fauth/icon.png" alt="FAuth Logo" width="200"/>
</div>

## Features
* **Premium account protection:** On join, the server runs standard Mojang authentication for premium accounts so they cannot be impersonated.
    * The Paper plugin requires the server setting `online-mode=false`, the plugin it self handles mojang authentication
* **Cracked player support:** Cracked players receive a separate account prefixed with `*` (for example, `*ThePangel`), allowing them to pick any username without colliding with existing Mojang accounts.
* **Native configuration-phase login screen:** All new players verify using an invite code, and cracked players register a password for future logins, handled directly through Minecraft's native Dialogs.
* **Invite-only access:** New players need a valid invite code to register, ensuring only people you invite can join.
* **Discord bot integration:** Invite codes can be given automatically by the Discord bot for admin-free registration.
* **Bedrock support:** Full compatibility with Bedrock players via Geyser + Floodgate.

## Usage

### Joining the Server

* **Premium and Bedrock players:** Enter your invite code on your first join. Every future join works just like a normal server.
* **Cracked players:** Enter your invite code and set a password on your first join. Your account is created as `*Name` (first come, first served). Your IP address is remembered for **30 days** (resetting on each login), so you only need to re-enter your password if you connect from a new IP or after 30 days of inactivity.

### Invite Codes

Admins can generate invite codes in-game or from the server console using `/fauth code`, or let users request them through the Discord bot. Make sure to configure command permissions and allowed Discord roles appropriately.

### Data Stored

Account data is stored locally in an SQLite database, including:
* UUID of the player
* Username and account type (`PREMIUM`, `OFFLINE`, or `BEDROCK`)
* Argon2 password hash (passwords are never stored in plain text)
* Row creation time
* Trusted IP addresses and expiration timestamps (only for cracked players)

### For curious devs 

#### Mod (Fabric/NeoForge)
To maintain online mode even with cracked/offline players we inject during the connection phase, after a failed mojang verification on cracked/offline clients, code to generate the players profile directly, as if the server was in offline mode, instead of kicking them, if the user is premium they verify with mojang and join as normal, this guarantees premium accounts are backed by mojang verification but cracked/offline can also join.
#### Plugin (Paper)
In Paper, since we cannot modify the servers code like we can in mods using mixins, we have to do some packet listening and modifications, manually handle encryption and manually verify with Mojang servers for premium players.

The downsides are, well offline mode, so no skins without a skin restorer plugin, which sucks.

## Supported Versions

Minecraft's native Dialogs were introduced in **1.21.6**, which FAuth uses for code and password input. All versions from **1.21.6 onward** will be supported (as fast as I can crank them out). Support for older versions (such as **1.21.1** for modded servers) is planned, after porting all dialog versions I will look how to handle it.

## License

Licensed under the **GNU General Public License v3.0**. See the [LICENSE](https://github.com/ThePangel/FAuth/blob/main/LICENSE) file for details.
