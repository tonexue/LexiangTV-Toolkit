// 把方形启动图标裁成圆形：ffmpeg 解码为裸 RGBA -> Node 加圆形 alpha -> ffmpeg 编码回 PNG。
// 用法: node make-round-icon.js <size> <input.png> <output.png>
const { spawnSync } = require('child_process');
const [sizeArg, input, output] = process.argv.slice(2);
const size = Number(sizeArg);
if (!size || !input || !output) {
  console.error('usage: node make-round-icon.js <size> <input.png> <output.png>');
  process.exit(1);
}

const decoded = spawnSync('ffmpeg', ['-v', 'error', '-i', input, '-f', 'rawvideo', '-pix_fmt', 'rgba', '-'], {
  maxBuffer: 256 * 1024 * 1024,
});
if (decoded.status !== 0 || decoded.stdout.length !== size * size * 4) {
  console.error('decode failed:', decoded.stderr.toString(), 'bytes:', decoded.stdout.length);
  process.exit(1);
}

const px = decoded.stdout;
const c = (size - 1) / 2;
const radius = size / 2;
for (let y = 0; y < size; y++) {
  for (let x = 0; x < size; x++) {
    const d = Math.hypot(x - c, y - c);
    const i = (y * size + x) * 4;
    if (d > radius) {
      px[i + 3] = 0;
    } else if (d > radius - 1.5) {
      px[i + 3] = Math.round(px[i + 3] * (radius - d) / 1.5);
    }
  }
}

const encoded = spawnSync('ffmpeg', [
  '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgba',
  '-s', `${size}x${size}`, '-i', '-', '-y', output,
], { input: px, maxBuffer: 256 * 1024 * 1024 });
if (encoded.status !== 0) {
  console.error('encode failed:', encoded.stderr.toString());
  process.exit(1);
}
console.log('round icon:', size, output);
