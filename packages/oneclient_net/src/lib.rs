mod cache;
mod config;
mod download;
mod delta;
mod download_queue;
mod error;
mod request;
mod response;
mod service;

pub mod status;

pub use cache::{EtagPolicy, Fetched, commit_etag, fetch_cached};
pub use config::NetConfig;
pub use download::{download_verified, download_verified_with_delta, fetch_verified, matches_on_disk};
pub use delta::{DeltaPlan, fetch_delta_plan};
pub use download_queue::{DownloadJob, download_queue, pause_download, prioritize_download};
pub use error::{NetworkFailure, RequestError, classify_network_failure, error_chain};
pub use request::*;
pub use response::*;
pub use service::RequestClient;
