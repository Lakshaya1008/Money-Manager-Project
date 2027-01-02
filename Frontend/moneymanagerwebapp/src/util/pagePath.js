// The router ignores capitals and a closing slash, so lookups by path have to as well.
export const pagePath = (pathname) => pathname.toLowerCase().replace(/(.)\/+$/, "$1");
