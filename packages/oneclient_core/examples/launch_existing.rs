#![recursion_limit = "256"]

#[cfg(debug_assertions)]
use oneclient_core::{LauncherResult, dev};

#[cfg(debug_assertions)]
#[tokio::main]
async fn main() -> LauncherResult<()> {
    let state = dev::initialize().await?;

    let version = std::env::args()
        .nth(1)
        .unwrap_or_else(|| "1.8.9".to_string());
    let should_launch = std::env::args().any(|arg| arg == "--launch");

    let mut matches = state
        .clusters
        .list()
        .await?
        .into_iter()
        .filter(|cluster| cluster.mc_version == version)
        .collect::<Vec<_>>();
    matches.sort_by_key(|cluster| cluster.last_played);

    for cluster in &matches {
        println!(
            "cluster id={} name={:?} folder={:?} version={} loader={:?} stage={:?} last_played={:?}",
            cluster.id,
            cluster.name,
            cluster.folder_name,
            cluster.mc_version,
            cluster.mc_loader,
            cluster.stage,
            cluster.last_played
        );
    }

    if !should_launch {
        return Ok(());
    }

    let Some(cluster) = matches.last() else {
        eprintln!("No installed cluster found for Minecraft {version}.");
        std::process::exit(2);
    };
    let Some(account) = state.auth.default_account_for_launch().await? else {
        eprintln!("No default Minecraft account is configured.");
        std::process::exit(3);
    };

    let game = oneclient_core::launch_cluster(&state, cluster.id, &account, true).await?;
    println!(
        "launched cluster_id={} pid={:?}",
        game.cluster_id, game.pid
    );

    // Keep the launcher state alive until Minecraft has completed early startup.
    tokio::time::sleep(std::time::Duration::from_secs(20)).await;
    Ok(())
}

#[cfg(not(debug_assertions))]
fn main() {
    eprintln!("launch_existing uses the launcher's debug-only event handler; run it without --release.");
}
