/** Message to show for a failed request: the server's own, if it sent one. */
export const errorMessage = (err, fallback) => err.response?.data?.message || fallback;

/** For lookups where "not found" just means "nothing there yet". Other errors still fail. */
export const nullIfNotFound = (request) => request.catch((err) => {
  if (err.response?.status === 404) return { data: null };
  throw err;
});
