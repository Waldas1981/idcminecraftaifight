// Compiles the mod sources + API stubs with the TeaVM-wasm javac and extracts .class files.
// Usage: node tools/compile.mjs [--stub-first]
import { spawn, spawnSync } from "node:child_process";
import { readFileSync, writeFileSync, mkdirSync, readdirSync, statSync, rmSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const stubsDir = path.join(root, "build26", "stubs");
const srcDir = path.join(root, "src", "main", "java");
const outDir = path.join(root, "build26", "classes");
const assets = path.join(root, "tools", "node_modules", "@wasm-oj", "toolchain-java", "assets");

function collect(dir, out = []) {
	for (const name of readdirSync(dir)) {
		const p = path.join(dir, name);
		if (statSync(p).isDirectory()) collect(p, out);
		else if (p.endsWith(".java")) out.push(p);
	}
	return out;
}

const stubFiles = collect(stubsDir);
const srcFiles = collect(srcDir);
console.log(`stubs: ${stubFiles.length}, sources: ${srcFiles.length}`);

// The bundled TeaVM javac crashes (Flow NPE) on ANY method-level annotation and
// on class-literal / nested-annotation element values, so @Override lines and
// the @Mixin/@Inject annotations are stripped from source before compiling;
// tools/patch-mixin.mjs re-inserts @Mixin/@Inject as RuntimeVisibleAnnotations
// in the compiled MinecraftClientMixin.class (what mixin reads at runtime).
const STRIP_LINE = /^\s*(?:@Override\b.*|@Mixin\s*\(.*\)|@Inject\s*\(.*\)|@FunctionalInterface\s*|import\s+org\.spongepowered\.asm\.mixin\.(?:Mixin|injection\.(?:Inject|At))\s*;)\s*$/;
function stripAnnotations(content) {
	return content.split("\n").filter((l) => !STRIP_LINE.test(l)).join("\n");
}

const files = [...stubFiles, ...srcFiles].map((p) => ({
	path: path.relative(root, p).split(path.sep).join("/"),
	content: stripAnnotations(readFileSync(p, "utf8")),
}));

const request = {
	paths: {
		compiler: path.join(assets, "java-teavm-0.13.1.compiler.wasm"),
		sdk: path.join(assets, "java-teavm-0.13.1.compile-classlib.bin"),
		runtime: path.join(assets, "java-teavm-0.13.1.runtime-classlib.bin"),
	},
	request: { optimization: "none", files },
};

const child = spawn(
	process.execPath,
	["--experimental-strip-types", "--disable-warning=ExperimentalWarning", path.join(root, "tools", "dist", "javac-direct.mjs")],
	{ stdio: ["pipe", "inherit", "inherit", "pipe"] },
);
let resp = "";
child.stdio[3].on("data", (d) => (resp += d));
child.on("close", (code) => {
	let r;
	try {
		r = JSON.parse(resp);
	} catch {
		console.error("no response from compiler stage, exit", code);
		process.exit(1);
	}
	if (!r.ok) {
		console.error("COMPILER CRASH:\n" + r.error);
		process.exit(1);
	}
	const res = r.result;
	if (!res.compiled) {
		console.error("=== COMPILE ERRORS ===");
		if (res.compileErr) console.error(res.compileErr.split("\n").slice(0, 12).join("\n"));
		for (const d of res.diagnostics || []) {
			console.error(`${d.file}:${d.line}: ${d.severity}: ${d.message}`);
		}
		process.exit(1);
	}
	if (res.extractErr) {
		console.error("extract failed:", res.extractErr);
		process.exit(1);
	}
	rmSync(outDir, { recursive: true, force: true });
	let n = 0;
	for (const [name, b64] of Object.entries(res.classFiles || {})) {
		// only ship our own package
		if (!name.startsWith("com/idcmcpvp/")) continue;
		const p = path.join(outDir, name);
		mkdirSync(path.dirname(p), { recursive: true });
		writeFileSync(p, Buffer.from(b64, "base64"));
		n++;
	}
	const warnings = (res.diagnostics || []).filter((d) => d.severity !== "error");
	console.log(`OK: compiled, ${n} mod class files -> build26/classes`);
	if (warnings.length) console.log(`(${warnings.length} warnings)`);

	// Re-insert the mixin annotations that the strip pass removed.
	const mixinClass = path.join(outDir, "com", "idcmcpvp", "humanpvp", "mixin", "MinecraftClientMixin.class");
	const patch = spawnSync(process.execPath, [path.join(root, "tools", "patch-mixin.mjs"), mixinClass], { stdio: "inherit" });
	if (patch.status !== 0) {
		console.error("mixin bytecode patch failed");
		process.exit(1);
	}
});
child.stdin.end(JSON.stringify(request));
