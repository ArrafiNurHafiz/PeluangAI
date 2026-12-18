const backend = process.env.BACKEND_ORIGIN || 'http://127.0.0.1:8000';

module.exports = {
  devIndicators: false,
  async rewrites() {
    // The private HTTPS gateway routes API calls itself, including login throttling.
    if (process.env.NODE_ENV === 'production' && !process.env.BACKEND_ORIGIN) return [];
    return [{ source: '/api/v1/:path*', destination: `${backend}/api/v1/:path*` }];
  },
};
