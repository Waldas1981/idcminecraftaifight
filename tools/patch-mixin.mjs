// Post-compile bytecode patcher for MinecraftClientMixin.class.
//
// The bundled TeaVM javac crashes (Flow$CaptureAnalyzer NPE) on ANY method-level
// annotation and on class-literal / nested-annotation element values, so the
// @Mixin / @Inject / @At annotations are stripped from source before compile and
// re-inserted here per JVMS 4.7.16/4.7.18:
//   - class-level @Mixin  -> RuntimeInvisibleAnnotations
//     (@Mixin is @Retention(RetentionPolicy.CLASS); mixin reads it with
//      Annotations.getInvisible in MixinInfo.readPriority)
//   - method-level @Inject -> RuntimeVisibleAnnotations
//     (@Inject is @Retention(RUNTIME); read with getSingleVisible in
//      InjectionInfo.findAnnotation)
//
// Usage: node tools/patch-mixin.mjs <path/to/MinecraftClientMixin.class>
import { readFileSync, writeFileSync } from "node:fs";

const file = process.argv[2];
if (!file) { console.error("usage: patch-mixin.mjs <class-file>"); process.exit(1); }
const buf = readFileSync(file);

// ---- parse ----
let pos = 0;
const u1 = () => buf[pos++];
const u2 = () => (buf[pos++] << 8) | buf[pos++];
const u4 = () => ((u2() << 16) | u2()) >>> 0;

if (u4() !== 0xcafebabe) throw new Error("bad magic");
u2(); // minor
u2(); // major
// constant pool
const cp = [{ tag: 0 }]; // index 0 = invalid
let origCpc = 0;
{
  const c = u2();
  origCpc = c;
  for (let i = 1; i < c; i++) {
    const tag = u1();
    const start = pos - 1;
    if (tag === 1) { const ln = u2(); pos += ln; }
    else if (tag === 7 || tag === 8 || tag === 16 || tag === 19 || tag === 20) pos += 2;
    else if (tag === 3 || tag === 4 || tag === 9 || tag === 10 || tag === 11 || tag === 12 || tag === 17 || tag === 18) pos += 4;
    else if (tag === 5 || tag === 6) {
      pos += 8;
      cp.push({ tag, raw: buf.subarray(start, pos) });
      cp.push({ tag: 0, wide: true });
      i++;
      continue;
    } else throw new Error(`unexpected cp tag ${tag} at ${start}`);
    cp.push({ tag, raw: buf.subarray(start, pos) });
  }
}
const utf8 = (s) => {
  const bytes = Buffer.from(s, "utf8");
  return Buffer.concat([Buffer.from([1, (bytes.length >> 8) & 0xff, bytes.length & 0xff]), bytes]);
};
const cpAppendUtf8 = (s) => { cp.push({ tag: 1, raw: utf8(s) }); return cp.length - 1; };
const cpAppendInt = (v) => {
  const b = Buffer.alloc(5); b[0] = 3; b.writeInt32BE(v, 1);
  cp.push({ tag: 3, raw: b }); return cp.length - 1;
};

const access = u2(), thisCls = u2(), superCls = u2();
const ifCount = u2(); const interfaces = []; for (let i = 0; i < ifCount; i++) interfaces.push(u2());
const readAttrs = () => {
  const n = u2(); const attrs = [];
  for (let i = 0; i < n; i++) { const name = u2(); const len = u4(); attrs.push({ name, data: Buffer.from(buf.subarray(pos, pos + len)) }); pos += len; }
  return attrs;
};
const readMembers = () => {
  const n = u2(); const out = [];
  for (let i = 0; i < n; i++) { const a = u2(), nm = u2(), ds = u2(); out.push({ access: a, name: nm, desc: ds, attrs: readAttrs() }); }
  return out;
};
const fields = readMembers();
const methods = readMembers();
const classAttrs = readAttrs();
if (pos !== buf.length) throw new Error(`trailing bytes: ${pos} != ${buf.length}`);

// ---- build appended constant-pool entries ----
const M = "org/spongepowered/asm/mixin/Mixin";
const I = "org/spongepowered/asm/mixin/injection/Inject";
const A = "org/spongepowered/asm/mixin/injection/At";
const M_DESC = "L" + M + ";", I_DESC = "L" + I + ";", A_DESC = "L" + A + ";";
const MC_DESC = "Lnet/minecraft/client/Minecraft;";
const iMixinDesc = cpAppendUtf8(M_DESC);
const iValue = cpAppendUtf8("value");
const iMcDesc = cpAppendUtf8(MC_DESC);
const iInjectDesc = cpAppendUtf8(I_DESC);
const iMethod = cpAppendUtf8("method");
const iStartAttack = cpAppendUtf8("startAttack");
const iStartUseItem = cpAppendUtf8("startUseItem");
const iAt = cpAppendUtf8("at");
const iAtDesc = cpAppendUtf8(A_DESC);
const iHead = cpAppendUtf8("HEAD");
const iCancellable = cpAppendUtf8("cancellable");
const iInt1 = cpAppendInt(1);

// element-value encoders
const evString = (idx) => Buffer.concat([Buffer.from([0x73]), u2b(idx)]);           // 's' + u2
const evClass = (idx) => Buffer.concat([Buffer.from([0x63]), u2b(idx)]);            // 'c' + u2 descriptor
const evBool1 = () => Buffer.concat([Buffer.from([0x5a]), u2b(iInt1)]);             // 'Z' + u2 int-const
const evArray = (vals) => Buffer.concat([Buffer.from([0x5b]), u2b(vals.length), ...vals]); // '[' + u2 n + values
const evNested = (typeIdx, pairs) => {                                             // '@' + u2 type + u2 n + pairs
  const parts = [Buffer.from([0x40]), u2b(typeIdx), u2b(pairs.length)];
  for (const [nIdx, v] of pairs) parts.push(u2b(nIdx), v);
  return Buffer.concat(parts);
};
function u2b(v) { const b = Buffer.alloc(2); b.writeUInt16BE(v, 0); return b; }
function u4b(v) { const b = Buffer.alloc(4); b.writeUInt32BE(v, 0); return b; }
const attr = (nameIdx, data) => Buffer.concat([u2b(nameIdx), u4b(data.length), data]);

// annotation payloads
const mixinAnn = Buffer.concat([
  u2b(1), u2b(iMixinDesc), u2b(1), u2b(iValue),
  evArray([evClass(iMcDesc)]),
]);
const injectAnn = (targetIdx) => Buffer.concat([
  u2b(1), u2b(iInjectDesc), u2b(3),
  u2b(iMethod), evArray([evString(targetIdx)]),
  u2b(iAt), evArray([evNested(iAtDesc, [[iValue, evString(iHead)]])]),
  u2b(iCancellable), evBool1(),
]);

// ---- apply ----
// Retention matters: @Mixin is @Retention(CLASS) and mixin reads it with
// Annotations.getInvisible(classNode, Mixin.class) -> RuntimeInvisibleAnnotations.
// @Inject is @Retention(RUNTIME), read via Annotations.getSingleVisible ->
// RuntimeVisibleAnnotations. (SpongePowered/Mixin: MixinInfo.readPriority,
// InjectionInfo.findAnnotation.)
const attrNameOf = (a) => (cp[a.name] && cp[a.name].tag === 1 ? Buffer.from(cp[a.name].raw.subarray(3)).toString("utf8") : "");
const already = classAttrs.some((a) => attrNameOf(a) === "RuntimeInvisibleAnnotations")
  || methods.some((m) => m.attrs.some((a) => attrNameOf(a) === "RuntimeVisibleAnnotations"));
if (already) {
  console.log(`already patched: ${file}`);
  process.exit(0);
}
classAttrs.push({ name: cpAppendUtf8("RuntimeInvisibleAnnotations"), data: mixinAnn });
for (const m of methods) {
  const name = cp[m.name] && cp[m.name].tag === 1 ? Buffer.from(cp[m.name].raw.subarray(3)).toString("utf8") : "";
  if (name === "humanpvp$gateAttack") m.attrs.push({ name: cpAppendUtf8("RuntimeVisibleAnnotations"), data: injectAnn(iStartAttack) });
  if (name === "humanpvp$gateUse") m.attrs.push({ name: cpAppendUtf8("RuntimeVisibleAnnotations"), data: injectAnn(iStartUseItem) });
}

// ---- serialize ----
const out = [];
const w = (b) => out.push(Buffer.isBuffer(b) ? b : Buffer.from(b));
const wu2 = (v) => { const b = Buffer.alloc(2); b.writeUInt16BE(v, 0); w(b); };
const wu4 = (v) => { const b = Buffer.alloc(4); b.writeUInt32BE(v, 0); w(b); };
wu4(0xcafebabe); wu2(0); wu2(65);
wu2(cp.length);
for (let i = 1; i < cp.length; i++) { if (cp[i].tag === 0) continue; w(cp[i].raw); }
wu2(access); wu2(thisCls); wu2(superCls);
wu2(interfaces.length); for (const x of interfaces) wu2(x);
const writeMembers = (arr) => {
  wu2(arr.length);
  for (const m of arr) {
    wu2(m.access); wu2(m.name); wu2(m.desc);
    wu2(m.attrs.length);
    for (const a of m.attrs) w(attr(a.name, a.data));
  }
};
writeMembers(fields);
writeMembers(methods);
wu2(classAttrs.length);
for (const a of classAttrs) w(attr(a.name, a.data));

const result = Buffer.concat(out);
writeFileSync(file, result);
console.log(`patched ${file}: ${buf.length} -> ${result.length} bytes, cp ${origCpc} -> ${cp.length}`);
