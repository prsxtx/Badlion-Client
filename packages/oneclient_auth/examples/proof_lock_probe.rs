//! Integration-test probe for the Java/Rust OS-lock boundary. Does not load accounts or use the network.
use std::{io::{self, Write}, time::Duration};
use oneclient_auth::session_join_guard;
use uuid::Uuid;

#[tokio::main(flavor = "current_thread")]
async fn main() {
    let args: Vec<String> = std::env::args().collect();
    let account = Uuid::parse_str(&args[1]).expect("probe UUID");
    let wait: u64 = args[2].parse().expect("probe wait");
    let hold: u64 = args[3].parse().expect("probe hold");
    match session_join_guard(account, Duration::from_millis(wait)).await {
        Ok(_guard) => {
            println!("acquired"); io::stdout().flush().unwrap();
            tokio::time::sleep(Duration::from_millis(hold)).await;
        }
        Err(error) if error.kind() == io::ErrorKind::TimedOut => {
            println!("busy"); std::process::exit(2);
        }
        Err(error) => { eprintln!("Probe lock failed: {error}"); std::process::exit(3); }
    }
}
