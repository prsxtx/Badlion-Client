use base64::{Engine, engine::general_purpose::STANDARD};
use minisign_verify::{PublicKey, Signature};
use std::{error::Error, fs};

fn main() -> Result<(), Box<dyn Error>> {
    let args: Vec<_> = std::env::args().skip(1).collect();
    if args.len() != 3 {
        return Err("Usage: verify-installer <public-key> <signature-file> <installer>".into());
    }
    let key = String::from_utf8(STANDARD.decode(fs::read_to_string(&args[0])?.trim()).map_err(|error| error.to_string())?)?;
    let signature = String::from_utf8(STANDARD.decode(fs::read_to_string(&args[1])?.trim()).map_err(|error| error.to_string())?)?;
    PublicKey::decode(&key)?.verify(&fs::read(&args[2])?, &Signature::decode(&signature)?, true)?;
    println!("Installer signature verified with the launcher's public key.");
    Ok(())
}
