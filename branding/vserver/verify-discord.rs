use discord_rich_presence::{DiscordIpc, DiscordIpcClient, activity::{Activity, Assets}};
use std::error::Error;

fn main() -> Result<(), Box<dyn Error>> {
    std::thread::spawn(|| { std::thread::sleep(std::time::Duration::from_secs(20)); std::process::exit(2); });
    let mut client = DiscordIpcClient::new("1570732629475729488");
    client.connect()?;
    let logo = "https://169.58.79.130/badlion/assets/badlion-logo.png";
    let result = (|| -> Result<(), Box<dyn Error>> {
        for (name, assets) in [
            ("menu", Assets::new().large_image(logo).large_text("Badlion Client")),
            ("server artwork", Assets::new().large_image("https://api.mcsrvstat.us/icon/eu.minemen.club").small_image(logo).large_text("Server artwork verification")),
        ] {
            client.set_activity(Activity::new().details("Checking Badlion RPC").assets(assets))?;
            let (_, response) = client.recv()?;
            if response.get("evt").and_then(|value| value.as_str()) == Some("ERROR") {
                return Err("Discord rejected the Rich Presence test".into());
            }
            let activity = response.get("data").ok_or("Discord did not acknowledge the activity")?;
            let public_name = activity.get("name").and_then(|value| value.as_str()).unwrap_or("not returned");
            println!("Discord acknowledged {name}; application={public_name}; artwork={}", activity.get("assets").is_some());
        }
        Ok(())
    })();
    client.clear_activity()?;
    let _ = client.recv();
    client.close()?;
    result
}
