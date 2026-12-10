const { spawnSync } = require("child_process");
const path = require("path");

const result = spawnSync("bash", [path.join(__dirname, "mark.sh")], { stdio: "inherit" });
process.exit(result.status ?? 1);
