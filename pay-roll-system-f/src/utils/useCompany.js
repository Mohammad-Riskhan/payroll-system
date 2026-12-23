import { useState, useEffect } from 'react';
import { organizationApi } from '../api/organizationApi';

let request = null; // the company rarely changes, so it is loaded once per page load

export const useCompany = () => {
  const [company, setCompany] = useState({});

  useEffect(() => {
    request ??= organizationApi.getCompany();
    request
      .then((res) => setCompany(res.data || {}))
      .catch(() => { request = null; });
  }, []);

  return company;
};
