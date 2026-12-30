// Test fixture: one independent SQLite connection/process making an OTP guess.
// Spawned by tests/security-hardening.test.mjs to exercise the cross-process
// attempt-counter race that a single Node event loop cannot reproduce.
import { loadConfig } from '../src/config.mjs';
import { openDatabase } from '../src/db.mjs';
import { AuthService } from '../src/services/auth.mjs';
import { TEST_SECRET } from './helpers.mjs';

const [dbPath, phone] = process.argv.slice(2);
const db = openDatabase(dbPath);
db.exec('PRAGMA busy_timeout = 10000');
const config = loadConfig(
  { NODE_ENV: 'test', APP_SECRET: TEST_SECRET },
  { loadDotEnv: false },
);
const auth = new AuthService({ db, config, sms: null, douyin: null });

process.stdout.write('ready\n');
process.stdin.resume();
process.stdin.once('data', () => {
  let result;
  try {
    auth.checkOtpCode({ phone, purpose: 'login', code: '000000' });
    result = { code: 'ACCEPTED' };
  } catch (error) {
    result = { code: error.code || 'ERROR', attemptsRemaining: error.details?.attemptsRemaining };
  }
  db.close();
  process.stdout.write(`${JSON.stringify(result)}\n`);
  process.exit(0);
});
