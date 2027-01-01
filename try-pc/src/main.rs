//! A practice PC for the Android app: Nubi's real connection (`crates/nubi-phone`) with made-up agents.
//! `cargo run` prints a new code every two minutes. Words after it: `old` sends no `can`, `off` turns every switch off, `locked`, `plain` (what Nubi sends today).
//! It writes each action it gets. Its key and phones are kept in `target/try-pc.json` of the repo, so a phone finds it again after a restart.
use nubi_phone::{Keep, Pc, Server};
use serde_json::{json, Value};
use std::path::Path;
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

const KEEP: &str = concat!(env!("CARGO_MANIFEST_DIR"), "/../../../target/try-pc.json");

#[derive(Clone)]
struct Desk(Arc<Mutex<Value>>);

fn now() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_millis() as u64
}

fn view(words: &[String]) -> Value {
    let has = |word: &str| words.iter().any(|w| w == word);
    let min = 60_000;
    let agent = |key: &str, provider: &str, state: &str, ago: u64, activity: &str, asked: &str, request: Value| {
        json!({ "key": key, "provider": provider, "name": key, "folder": key, "cwd": format!("C:\\Work\\{key}"), "state": state, "activity": activity, "stuck": "", "asked": asked,
            "error": null, "changed_ms": now() - ago * min, "started_ms": now() - ago * min, "story": [{ "text": "Read the code", "result": "", "files": [] }, { "text": "", "result": "", "files": ["src/cart.ts", "src/total.ts"] }, { "text": "Ran the tests", "result": "42 pass", "files": [] }],
            "done": null, "queue": [], "can_type": true, "has_chat": true, "in_terminal": false, "request": request })
    };
    let request = |id: u64, kind: &str, tool: &str, ago: u64, input: Value| json!({ "id": id, "kind": kind, "tool": tool, "input": input, "created_ms": now() - ago * min, "expires_ms": now() + min });
    let mut done = agent("travel-blog", "claude", "idle", 95, "", "", Value::Null);
    done["story"] = json!([]);
    done["done"] = json!({ "message": "The contact form sends mail again. The key had run out.", "ended_ms": now(), "asked": "The contact form does not work", "story": [{ "text": "Found the mail key", "result": "run out", "files": [] }] });
    let mut works = agent("recipe-box", "claude", "working", 12, "Writing the page for soups", "Add a page for soups", Value::Null);
    works["queue"] = json!([{ "id": 1, "text": "Then check it on a small screen" }]);
    let mut view = json!({
        "pc": { "name": "PRACTICE-PC", "locked": has("locked"), "battery": 78, "charging": false },
        "agents": [
            agent("billing-api", "claude", "waiting", 4, "", "Let people remove a coupon", request(1, "question", "AskUserQuestion", 4, json!({ "questions": [{ "question": "Should a removed coupon be usable again?", "header": "Coupon", "multiSelect": false, "options": [{ "label": "Yes, at once", "description": "The person can type it again" }, { "label": "No, never", "description": "" }] }] }))),
            agent("website", "claude", "waiting", 2, "", "Publish the new pages", request(2, "permission", "Bash", 2, json!({ "command": "npm run build && git push origin main", "description": "Builds the pages and sends them to GitHub" }))),
            agent("survey", "codex", "waiting", 1, "", "Plan the survey", request(3, "question", "AskUserQuestion", 1, json!({ "questions": [{ "question": "Who gets it?", "multiSelect": true, "options": [{ "label": "Customers" }, { "label": "Staff" }] }, { "question": "How long?", "multiSelect": false, "options": [{ "label": "Short" }, { "label": "Long" }] }] }))),
            works, agent("photo-sort", "codex", "working", 1, "Reading 1200 dates", "Sort by the date taken", Value::Null), done,
        ],
        "usage": [], "folders": [{ "id": "f1", "name": "recipe-box", "path": "C:\\Work\\recipe-box" }, { "id": "f2", "name": "new-place", "path": "C:\\Work\\new-place" }, { "id": "f3", "name": "broken", "path": "C:\\Work\\broken" }], "starts": [],
    });
    if !has("old") {
        view["can"] = json!({ "allow": !has("off"), "start": !has("off"), "rules": false, "unlock": false, "terminal": false });
    }
    // Proposed in docs/plans/2026-12-30-iphone-messages.md; `plain` leaves them out, like Nubi today.
    if !has("old") && !has("plain") {
        view["can"]["stop"] = json!(true);
        for (name, part) in [
            ("usage", json!([{ "provider": "claude", "status": "ok", "windows": [{ "id": "5h", "label": "5h", "used_percent": 34, "resets_at": now() / 1000 + 9000 }] }])),
            ("controls", json!({ "tiles": [{ "id": "vol", "name": "Volume", "kind": "level", "value": 42 }, { "id": "night", "name": "Night light", "kind": "toggle", "on": false }, { "id": "shot", "name": "Screenshot", "kind": "press" }] })),
            ("clips", json!([{ "id": "a", "kind": "text", "text": "From the practice PC", "at_ms": now() }])),
            ("shelf", json!([{ "id": "big", "name": "big.bin", "bytes": BIG }])),
            ("note", json!({ "text": "A note", "version": 1 })),
            ("timer", json!({ "minutes": 25 })),
            ("today", json!({ "finished": 2 })),
        ] {
            view[name] = part;
        }
    }
    view
}

/// Larger than one message to the PC, to try files in both directions.
const BIG: usize = 700_000;

impl Desk {
    fn change(&self, key: &str, change: impl FnOnce(&mut Value)) -> Result<(), String> {
        let mut view = self.0.lock().unwrap();
        let agent = view["agents"].as_array_mut().unwrap().iter_mut().find(|a| a["key"] == key || a["request"]["id"].to_string() == key).ok_or("This has already been answered")?;
        agent["changed_ms"] = json!(now());
        change(agent);
        Ok(())
    }

    /// A start goes on by itself: f1 runs, f2 asks for trust, f3 fails.
    fn later(&self, id: u64, folder: String, trusted: bool) {
        let desk = self.clone();
        std::thread::spawn(move || {
            std::thread::sleep(Duration::from_millis(1500));
            let mut view = desk.0.lock().unwrap();
            let Some(start) = view["starts"].as_array_mut().unwrap().iter_mut().find(|s| s["id"] == id) else { return };
            match folder.as_str() {
                "f3" => (start["state"], start["why"]) = (json!("failed"), json!("It asks you to sign in at the PC.")),
                "f2" if !trusted => start["state"] = json!("trust"),
                _ => (start["state"], start["key"]) = (json!("running"), json!("photo-sort")),
            }
        });
    }
}

impl Pc for Desk {
    fn view(&self, _phone: &str) -> Value {
        self.0.lock().unwrap().clone()
    }

    fn act(&self, _phone: &str, action: &Value) -> Result<Value, String> {
        let shown = action.to_string();
        println!("GOT {}", shown.chars().take(300).collect::<String>());
        let key = action["key"].as_str().unwrap_or_default();
        let request = action["request"].to_string();
        let works = |a: &mut Value| (a["request"], a["state"], a["activity"]) = (Value::Null, json!("working"), json!("Going on"));
        match action["do"].as_str().unwrap_or_default() {
            "tell" if action["text"] == "fail" => return Err("The terminal of this agent is closed".into()),
            "tell" => self.change(key, |a| a["queue"].as_array_mut().unwrap().push(json!({ "id": now() % 100_000, "text": action["text"] })))?,
            "untell" => self.change(key, |a| a["queue"].as_array_mut().unwrap().retain(|job| job["id"] != action["task"]))?,
            "allow" | "answer" => self.change(&request, works)?,
            "deny" => self.change(&request, |a| (a["request"], a["state"], a["activity"]) = (Value::Null, json!("idle"), json!("You said no")))?,
            "lock" => self.0.lock().unwrap()["pc"]["locked"] = json!(true),
            "chat" => {
                let end = action["before"].as_u64().unwrap_or(90);
                let from = end.saturating_sub(30);
                let lines: Vec<_> = (from..end).map(|n| match n % 3 {
                    0 => json!({ "kind": "me", "text": format!("Message {n}: please go on"), "output": "", "failed": false }),
                    1 => json!({ "kind": "agent", "text": format!("Answer {n}: I looked at the totals and they are right now."), "output": "", "failed": false }),
                    _ => json!({ "kind": "command", "text": format!("npm test -- part{n}"), "output": if n % 2 == 0 { "42 pass" } else { "1 failed: total is 0" }, "failed": n % 2 == 1 }),
                }).collect();
                return Ok(json!({ "lines": lines, "older": if from == 0 { Value::Null } else { json!(from) } }));
            }
            "stop" => self.change(key, |a| (a["state"], a["activity"]) = (json!("idle"), json!("Stopped")))?,
            "set" => {
                let mut view = self.0.lock().unwrap();
                let tile = view["controls"]["tiles"].as_array_mut().unwrap().iter_mut().find(|t| t["id"] == action["tile"]).ok_or("There is no such tile")?;
                for name in ["on", "value"] {
                    if !action[name].is_null() {
                        tile[name] = action[name].clone();
                    }
                }
            }
            "press" => {}
            "daily" => return Ok(json!({ "lines": [{ "id": "a", "text": "Fixes in shop: the login works again" }, { "id": "b", "text": "New work in blog: a page for soups - not finished" }], "formats": ["Bullets", "Email"] })),
            "daily-write" => return Ok(json!({ "text": format!("Written on the practice PC as {}.", action["format"].as_str().unwrap_or_default()) })),
            "timer" => self.0.lock().unwrap()["timer"] = json!({ "minutes": action["minutes"], "ends_ms": action["minutes"].as_u64().map(|m| now() + m * 60_000) }),
            "note" => self.0.lock().unwrap()["note"] = json!({ "text": action["text"], "version": action["version"].as_u64().unwrap_or(0) + 1 }),
            "get" => return Ok(json!({ "data": if action["of"] == "big" { "AAAA".repeat(BIG / 3) } else { "RnJvbSB0aGUgcHJhY3RpY2UgUEM=".into() } })),
            "put" => {
                let mut view = self.0.lock().unwrap();
                // Base64: three bytes are four letters.
                let sum = view["upload"].as_u64().unwrap_or(0) + action["data"].as_str().unwrap_or_default().trim_end_matches('=').len() as u64 * 3 / 4;
                let last = action["part"].as_u64() == action["parts"].as_u64().map(|n| n - 1);
                view["upload"] = json!(if last { 0 } else { sum });
                if last {
                    let list = action["what"].as_str().map(|w| if w == "clip" { "clips" } else { "shelf" }).unwrap();
                    println!("PUT {sum} bytes in {} parts to {list}", action["parts"]);
                    view[list].as_array_mut().unwrap().insert(0, json!({ "id": action["upload"], "name": action["name"], "kind": action["kind"], "text": "Sent from the phone", "bytes": sum, "at_ms": now(), "mine": true }));
                }
            }
            "start" => {
                let (id, folder) = (now() % 100_000, action["folder"].as_str().unwrap_or_default().to_string());
                self.0.lock().unwrap()["starts"].as_array_mut().unwrap().push(json!({ "id": id, "folder": folder, "who": action["who"], "state": "starting", "why": "", "key": null }));
                self.later(id, folder, false);
                return Ok(json!({ "start": id }));
            }
            "trust" => {
                let id = action["start"].as_u64().unwrap_or_default();
                self.0.lock().unwrap()["starts"].as_array_mut().unwrap().iter_mut().filter(|s| s["id"] == id).for_each(|s| s["state"] = json!("starting"));
                self.later(id, "f2".into(), true);
            }
            "forget-start" => self.0.lock().unwrap()["starts"].as_array_mut().unwrap().retain(|s| s["id"] != action["start"]),
            _ => return Err("This Nubi does not know that. Update it.".into()),
        }
        Ok(Value::Null)
    }

    fn save(&self, keep: &Keep) -> Result<(), String> {
        std::fs::write(KEEP, serde_json::to_vec(keep).unwrap()).map_err(|error| error.to_string())
    }
}

#[tokio::main]
async fn main() -> Result<(), nubi_phone::Error> {
    let words: Vec<String> = std::env::args().skip(1).collect();
    let keep = if Path::new(KEEP).exists() { serde_json::from_slice(&std::fs::read(KEEP)?)? } else { Keep::new() };
    let server = Server::start(keep, Desk(Arc::new(Mutex::new(view(&words)))), true).await?;
    loop {
        // The addresses are not in `new_code` yet; the app must take a code with and without them.
        let near: Vec<_> = server.addr().ip_addrs().filter(|a| a.is_ipv4()).map(|a| a.to_string()).take(6).collect();
        println!("CODE {}:{}", server.new_code(), near.join(","));
        tokio::time::sleep(nubi_phone::CODE_LIVES).await;
    }
}
