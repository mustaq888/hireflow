import React, {useEffect, useState} from 'react';
import {createRoot} from 'react-dom/client';
import './style.css';

const stages = {
  APPLIED: ['SCREENING','REJECTED'], SCREENING: ['INTERVIEW','REJECTED'],
  INTERVIEW: ['OFFER','REJECTED'], OFFER: ['HIRED','REJECTED'], HIRED: [], REJECTED: []
};
const stageLabel = {APPLIED:'Applied',SCREENING:'Screening',INTERVIEW:'Interview',OFFER:'Offer',HIRED:'Hired',REJECTED:'Rejected'};
const routes = [['overview','Overview'],['jobs','Jobs'],['candidates','Candidates'],['pipeline','Pipeline']];
const origin = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '');
const readRoute = () => location.hash.slice(2) || 'overview';
const demo = new URLSearchParams(location.search).get('demo') === '1';

const demoJobs = [
  {id: 1, title: 'Java Backend Engineer', description: 'Design and maintain APIs for a recruiting platform.', state: 'OPEN'},
  {id: 2, title: 'Frontend Developer', description: 'Build accessible React interfaces for hiring teams.', state: 'CLOSED'}
];
const demoCandidates = [
  {id: 1, full_name: 'Alex Rivera', email: 'alex@example.com'},
  {id: 2, full_name: 'Jamie Chen', email: 'jamie@example.com'},
  {id: 3, full_name: 'Sam Taylor', email: 'sam@example.com'}
];
const demoApplications = [
  {id: 1, full_name: demoCandidates[0].full_name, title: demoJobs[0].title, stage: 'INTERVIEW'},
  {id: 2, full_name: demoCandidates[1].full_name, title: demoJobs[0].title, stage: 'SCREENING'},
  {id: 3, full_name: demoCandidates[2].full_name, title: demoJobs[1].title, stage: 'HIRED'}
];
const demoTransitions = {
  1: ['APPLIED', 'SCREENING', 'INTERVIEW'],
  2: ['APPLIED', 'SCREENING'],
  3: ['APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'HIRED']
};

function readDemoRows(route, filter) {
  if (route === 'overview') {
    return Object.keys(stages).map(stage => ({
      stage, total: demoApplications.filter(row => row.stage === stage).length
    }));
  }
  if (route === 'pipeline') return demoApplications.filter(row => !filter || row.stage === filter);
  const query = filter.trim().toLowerCase();
  if (route === 'jobs') return demoJobs.filter(row => [row.title, row.description].some(value => value.toLowerCase().includes(query)));
  if (route === 'candidates') return demoCandidates.filter(row => [row.full_name, row.email].some(value => value.toLowerCase().includes(query)));
  return [];
}

function App() {
  const [route,setRoute] = useState(readRoute);
  const [authorization,setAuthorization] = useState('');
  const [error,setError] = useState('');
  const [busy,setBusy] = useState(false);
  const [revision,setRevision] = useState(0);
  const [page,setPage] = useState(0);
  const [filter,setFilter] = useState('');
  const [result,setResult] = useState(null);
  const rows = demo ? readDemoRows(route, filter) : result?.route === route ? result.rows : [];
  const [history,setHistory] = useState([]);
  const [selected,setSelected] = useState(null);

  useEffect(() => {
    function changeRoute() {
      setRoute(readRoute()); setPage(0); setFilter(''); setError(''); setSelected(null);
    }
    window.addEventListener('hashchange', changeRoute);
    return () => window.removeEventListener('hashchange', changeRoute);
  }, []);

  async function request(path, init = {}, token = authorization) {
    const response = await fetch(origin + '/api' + path, {
      ...init, headers: {Authorization: token, ...(init.body && {'Content-Type':'application/json'})}
    });
    if (!response.ok) {
      if (response.status === 401) throw new Error('Authorization failed. Check the workspace password.');
      const problem = await response.json().catch(() => ({}));
      throw new Error(problem.detail || 'Request failed (' + response.status + ').');
    }
    return response.status === 204 ? null : response.json();
  }

  useEffect(() => {
    if (demo || !authorization) return;
    const controller = new AbortController();
    const query = new URLSearchParams({page, [route === 'pipeline' ? 'stage' : 'q']: filter});
    const path = route === 'overview' ? '/metrics' : route === 'pipeline' ? '/applications?' + query : '/' + route + '?' + query;
    if (!routes.some(([key]) => key === route)) return;
    setBusy(true); setResult(null); setError('');
    request(path, {signal: controller.signal}).then(data => {
      if (!controller.signal.aborted) setResult({route, rows:data});
    }).catch(e => {
      if (!controller.signal.aborted) setError(e.message);
    }).finally(() => { if (!controller.signal.aborted) setBusy(false); });
    return () => controller.abort();
  }, [authorization,route,page,filter,revision]);

  async function signIn(event) {
    event.preventDefault();
    const password = new FormData(event.currentTarget).get('password');
    const bytes = new TextEncoder().encode('recruiter:' + password);
    const token = 'Basic ' + btoa(String.fromCharCode(...bytes));
    setError(''); setBusy(true);
    try { await request('/metrics', {}, token); setAuthorization(token); }
    catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  async function submit(event, path, transform = fields => fields) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = transform(Object.fromEntries(new FormData(form)));
    setError(''); setBusy(true);
    try {
      await request(path, {method:'POST',body:JSON.stringify(data)});
      form.reset(); setPage(0); setRevision(n => n+1);
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  async function changeJobState(job) {
    setBusy(true); setError('');
    try {
      await request('/jobs/'+job.id+'/state', {
        method:'PATCH',
        body:JSON.stringify({expectedState:job.state,state:job.state==='OPEN' ? 'CLOSED' : 'OPEN'})
      });
      setRevision(n=>n+1);
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  async function showHistory(row) {
    setSelected(row); setHistory([]); setError('');
    if (demo) {
      const transitions = demoTransitions[row.id];
      setHistory(transitions.slice(1).map((stage, index) => ({
        previous_stage: transitions[index], next_stage: stage,
        changed_at: new Date(Date.UTC(2026, 11, 7 + index)).toISOString()
      })));
      return;
    }
    try { setHistory(await request('/applications/'+row.id+'/history')); }
    catch (e) { setError(e.message); }
  }

  async function move(row, target) {
    setBusy(true); setError('');
    try {
      await request('/applications/'+row.id+'/stage', {method:'PATCH',body:JSON.stringify({stage:target,version:row.version})});
      setRevision(n => n+1);
      if (selected?.id === row.id) await showHistory(row);
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  if (!demo && !authorization) return <main className="sign-in"><div className="brand">HireFlow</div><h1>Recruiting workspace</h1>
    <p>Sign in to manage roles, candidates and hiring decisions.</p>
    <form onSubmit={signIn}><label>Workspace password<input type="password" name="password" required autoComplete="current-password"/></label>
    <button disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button></form>
    <p><a href="?demo=1">Explore the public demo</a></p>
    {error && <p role="alert" className="error">{error}</p>}</main>;

  const heading = routes.find(([key]) => key === route)?.[1];
  return <div className="workspace"><aside><div className="brand">HireFlow</div>
      <nav aria-label="Workspace">{routes.map(([key,label]) => <a key={key} aria-current={key === route ? 'page' : undefined} href={'#/'+key}>{label}</a>)}</nav>
      {demo ? <a href="./">Workspace sign-in</a> : <button className="sign-out" onClick={() => {setAuthorization('');setHistory([]);setResult(null);setError('');}}>Sign out</button>}
    </aside><main><header><p className="context">{demo ? 'Public demo · Read-only sample data' : 'Recruiting workspace'}</p><h1>{heading || 'Page not found'}</h1></header>
    {error && <p role="alert" className="error">{error}</p>}
    {busy && <p role="status">Loading workspace data…</p>}
    {route === 'overview' && <section className="metrics" aria-label="Applications by stage">{Object.keys(stages).map(stage =>
      <article key={stage}><span>{stageLabel[stage]}</span><strong>{busy ? '–' : error ? '–' : (rows.find(row=>row.stage===stage)?.total ?? 0)}</strong></article>)}</section>}
    {!demo && route === 'jobs' && <details><summary>Add a job</summary><form onSubmit={event=>submit(event,'/jobs')}>
      <label>Job title<input name="title" required maxLength="160"/></label>
      <label>Job description<textarea name="description" required maxLength="8000"/></label><button disabled={busy}>Create job</button></form></details>}
    {!demo && route === 'candidates' && <details><summary>Add a candidate</summary><form onSubmit={event=>submit(event,'/candidates')}>
      <label>Full name<input name="name" required maxLength="160"/></label>
      <label>Email<input name="email" type="email" required maxLength="254"/></label><button disabled={busy}>Create candidate</button></form></details>}
    {!demo && route === 'pipeline' && <details><summary>Link a candidate to a job</summary><form onSubmit={event=>submit(event,'/applications',data=>({jobId:Number(data.jobId),candidateId:Number(data.candidateId)}))}>
      <label>Job ID<input name="jobId" type="number" min="1" required/></label>
      <label>Candidate ID<input name="candidateId" type="number" min="1" required/></label><button disabled={busy}>Create application</button></form></details>}
    {heading && route !== 'overview' && <section className="records" aria-label={heading}>
      <form onSubmit={event=>{event.preventDefault();setPage(0);setFilter(new FormData(event.currentTarget).get('filter'));}}>
        {route==='pipeline' ? <label>Filter by stage<select name="filter" defaultValue={filter}><option value="">All stages</option>
          {Object.keys(stages).map(stage=><option key={stage} value={stage}>{stageLabel[stage]}</option>)}</select></label>
          : <label>Search<input name="filter" type="search" maxLength="160" key={route} defaultValue={filter}/></label>}
        <button disabled={busy}>Apply filter</button>
      </form>
      {!busy && !error && !rows.length && <p>No matching records on this page.</p>}
      {rows.map(row=><article className="record" key={row.id}><div>
        <h2>{route==='pipeline' ? row.full_name : row.title || row.full_name}</h2>
        <p>#{row.id} · {row.state || row.email || stageLabel[row.stage]}</p>
        {row.description && <p>{row.description}</p>}{route==='pipeline' && <p>{row.title}</p>}</div>
        {!demo && route==='jobs' && ['OPEN','CLOSED'].includes(row.state) && <div className="actions">
          <button disabled={busy} onClick={()=>changeJobState(row)} aria-label={(row.state==='OPEN' ? 'Close ' : 'Reopen ') + row.title}>
            {row.state==='OPEN' ? 'Close job' : 'Reopen job'}
          </button>
        </div>}
        {route==='pipeline' && <div className="actions"><button onClick={()=>showHistory(row)}>History</button>
          {!demo && stages[row.stage].map(stage=><button disabled={busy} key={stage} onClick={()=>move(row,stage)}>{stageLabel[stage]}</button>)}</div>}
      </article>)}
      <div className="pages"><button disabled={busy || !page} onClick={()=>setPage(page-1)}>Previous</button><span>Page {page+1}</span>
        <button disabled={busy || rows.length<20} onClick={()=>setPage(page+1)}>Next</button></div>
    </section>}
    {route==='pipeline' && selected && <section aria-label="Stage history"><h2>History · {selected.full_name}</h2>
      {!history.length && <p>No stage changes recorded.</p>}
      <ul>{history.map((row,index)=><li key={index}>{stageLabel[row.previous_stage]} → {stageLabel[row.next_stage]} · {new Date(row.changed_at).toLocaleString()}</li>)}</ul>
      <button onClick={()=>setSelected(null)}>Close history</button></section>}
  </main></div>;
}

createRoot(document.getElementById('root')).render(<App/>);
