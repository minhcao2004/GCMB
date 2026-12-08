// Start the project's React development server with the isolated schema39 API.
const path = require('node:path');
const { createRequire } = require('node:module');

const frontend = path.resolve(__dirname, '../../../frontend');
const frontendRequire = createRequire(path.join(frontend, 'package.json'));
process.chdir(frontend);
process.env.HOST = '127.0.0.1';
process.env.PORT = '30039';
process.env.BROWSER = 'none';
process.env.DANGEROUSLY_DISABLE_HOST_CHECK = 'true';
process.env.REACT_APP_API_BASE_URL = '/api/v1';

// CRA reads the cached package object. This override applies to this process only.
frontendRequire('./package.json').proxy = 'http://127.0.0.1:18039';
frontendRequire('react-scripts/scripts/start.js');
