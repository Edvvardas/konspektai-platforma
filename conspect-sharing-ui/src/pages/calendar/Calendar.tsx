import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent, type MouseEvent } from 'react';
import { Link as RouterLink, useNavigate, useSearchParams } from 'react-router-dom';
import {
  Box, Button, Card, CardContent, Chip, FormControlLabel, IconButton, Link, Paper, Radio, RadioGroup, Stack,
  TextField, Typography,
} from '@mui/material';
import EventRounded from '@mui/icons-material/EventRounded';
import AddRounded from '@mui/icons-material/AddRounded';
import ChevronLeftRounded from '@mui/icons-material/ChevronLeftRounded';
import ChevronRightRounded from '@mui/icons-material/ChevronRightRounded';
import NotificationsActiveRounded from '@mui/icons-material/NotificationsActiveRounded';
import { api, formJson } from '../../api';
import { PageLoader } from '../../auth';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CalendarEntry, CalendarView } from '../../types';
import EmptyState from '../../components/EmptyState';
import PageHeader from '../../components/PageHeader';
import SelectField from '../../components/SelectField';
import { EntryPopover, QuickCreatePopover } from './CalendarPopovers';

const WEEKDAYS = ['Pr', 'An', 'Tr', 'Kt', 'Pn', 'Še', 'Sk'];

interface CreateAt { anchor: HTMLElement; date: string }
interface EntryAt { anchor: HTMLElement; entry: CalendarEntry }

/** Pakeičia YYYY-MM mėnesiu per `delta` mėnesių (skaičiuojama be laiko juostų). */
function shiftMonth(ym: string, delta: number): string {
  const [y, m] = ym.split('-').map(Number);
  const index = y * 12 + (m - 1) + delta;
  const year = Math.floor(index / 12);
  const monthNo = (index % 12) + 1;
  return `${year}-${String(monthNo).padStart(2, '0')}`;
}

export default function Calendar() {
  const [params] = useSearchParams();
  const month = params.get('month');
  const { data, reload } = useApi<CalendarView>(`/api/calendar${month ? `?month=${month}` : ''}`);
  const navigate = useNavigate();
  const flash = useFlash();
  const [createAt, setCreateAt] = useState<CreateAt | null>(null);
  const [entryAt, setEntryAt] = useState<EntryAt | null>(null);
  const popoverOpen = createAt !== null || entryAt !== null;

  // Paskutinis žinomas rodomas mėnuo (išlieka, kai useApi išvalo duomenis keičiant kelią).
  const shownMonthRef = useRef<string | null>(null);
  if (data?.month) shownMonthRef.current = data.month;
  // Mėnuo, į kurį jau nukreipta navigacija, bet URL dar neatsinaujino (greiti ← → paspaudimai).
  const pendingMonthRef = useRef<string | null>(null);
  useEffect(() => {
    if (pendingMonthRef.current === month) pendingMonthRef.current = null;
  }, [month]);

  // ← / → keeps moving between months while no input is focused and no popover is open.
  useEffect(() => {
    if (popoverOpen) return;
    const onKey = (e: globalThis.KeyboardEvent) => {
      if (e.defaultPrevented || e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
      const target = e.target as HTMLElement | null;
      if (target && (target.isContentEditable || target.matches('input, textarea, select'))) return;
      const base = pendingMonthRef.current ?? month ?? shownMonthRef.current;
      if (!base) return;
      e.preventDefault();
      const next = shiftMonth(base, e.key === 'ArrowLeft' ? -1 : 1);
      pendingMonthRef.current = next;
      navigate(`/calendar?month=${next}`);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [popoverOpen, month, navigate]);

  if (!data) return <PageLoader />;

  const create = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    try {
      const result = await api<{ id: string; message: string }>('/api/calendar', { body: formJson(e.currentTarget) });
      flash.success(result.message, `/calendar/${result.id}`);
      navigate(`/calendar/${result.id}`);
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  // „Naujas“ mygtukas: šiandien, jei rodomas šis mėnuo; kitaip – pirmoji rodomo mėnesio diena.
  const openDefaultCreate = (anchor: HTMLElement) => {
    const days = data.weeks.flat();
    const date = (days.find((d) => d.today) ?? days.find((d) => d.inMonth))?.date;
    if (date) setCreateAt({ anchor, date });
  };

  const openCreate = (anchor: HTMLElement, date: string) => setCreateAt({ anchor, date });

  const onCellKeyDown = (e: KeyboardEvent<HTMLElement>, date: string) => {
    if (e.target !== e.currentTarget) return;
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      openCreate(e.currentTarget, date);
    }
  };

  const openEntry = (e: MouseEvent<HTMLElement>, entry: CalendarEntry) => {
    e.stopPropagation();
    setEntryAt({ anchor: e.currentTarget, entry });
  };

  const afterChange = () => {
    setCreateAt(null);
    setEntryAt(null);
    reload();
  };

  return (
    <>
      <PageHeader title="Atsiskaitymų kalendorius" icon={<EventRounded />}
                  actions={
                    <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                      <Button variant="contained" startIcon={<AddRounded />} data-testid="add-assessment"
                              onClick={(e) => openDefaultCreate(e.currentTarget)}>Naujas</Button>
                      <Button component={RouterLink} to="/calendar/settings" variant="outlined"
                              startIcon={<NotificationsActiveRounded />} data-testid="reminder-settings">Priminimų nustatymai</Button>
                    </Stack>
                  } />
      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 2.2fr) minmax(280px, 1fr)' }, alignItems: 'start' }}>
        <Stack spacing={3}>
          <Paper variant="outlined" sx={{ p: { xs: 1.5, md: 2.5 } }}>
            <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', mb: 2, gap: 1 }}>
              <IconButton component={RouterLink} to={`/calendar?month=${shiftMonth(data.month, -1)}`} data-testid="prev-month" aria-label="Ankstesnis mėnuo"><ChevronLeftRounded /></IconButton>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', minWidth: 0 }}>
                <Typography variant="h3" data-testid="month-label" noWrap>{data.monthLabel}</Typography>
                <Button component={RouterLink} to="/calendar" size="small" variant="outlined" data-testid="today-button">Šiandien</Button>
              </Stack>
              <IconButton component={RouterLink} to={`/calendar?month=${shiftMonth(data.month, 1)}`} data-testid="next-month" aria-label="Kitas mėnuo"><ChevronRightRounded /></IconButton>
            </Stack>
            <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(7, minmax(0, 1fr))', gap: 0.75 }}>
              {WEEKDAYS.map((d) => (
                <Typography key={d} variant="caption" sx={{ textAlign: 'center', fontWeight: 700, color: 'text.secondary' }}>{d}</Typography>
              ))}
              {data.weeks.flat().map((day) => (
                <Box key={day.date}
                     role="button"
                     tabIndex={0}
                     aria-label={`Sukurti atsiskaitymą: ${day.date}`}
                     onClick={(e) => openCreate(e.currentTarget, day.date)}
                     onKeyDown={(e) => onCellKeyDown(e, day.date)}
                     className="calendar-cell"
                     sx={{
                       minHeight: { xs: 64, md: 96 }, p: 0.75, borderRadius: '4px', border: 1,
                       borderColor: day.today ? 'primary.main' : 'divider',
                       bgcolor: day.today ? 'action.selected' : day.inMonth ? 'background.paper' : 'action.hover',
                       opacity: day.inMonth ? 1 : 0.55, overflow: 'hidden',
                       cursor: 'pointer', transition: 'background-color 120ms, border-color 120ms',
                       '&:hover': { borderColor: 'primary.light', bgcolor: day.today ? 'action.selected' : 'action.hover' },
                       '&:hover .calendar-cell-add': { opacity: 0.6 },
                       '&:focus-visible': { outline: 2, outlineColor: 'primary.main', outlineOffset: 1 },
                     }}>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="caption" sx={{ fontWeight: 700 }}>{day.dayOfMonth}</Typography>
                    <AddRounded className="calendar-cell-add" sx={{ fontSize: 14, opacity: 0, color: 'text.secondary' }} />
                  </Stack>
                  {day.entries.map((e) => (
                    <Box key={e.id} component="button" type="button" data-testid="calendar-event" title={e.title}
                         onClick={(ev) => openEntry(ev, e)}
                         sx={{
                           display: 'block', width: '100%', mt: 0.5, px: 0.75, py: 0.25, borderRadius: 1, border: 0,
                           fontSize: 12, fontWeight: 600, fontFamily: 'inherit', textAlign: 'left', cursor: 'pointer',
                           textDecoration: e.cancelled ? 'line-through' : 'none', whiteSpace: 'nowrap', overflow: 'hidden',
                           textOverflow: 'ellipsis', color: e.group ? '#6B3E00' : 'primary.contrastText',
                           bgcolor: e.group ? 'secondary.light' : 'primary.main', opacity: e.cancelled ? 0.5 : 1,
                           '&:hover': { filter: 'brightness(0.95)' },
                         }}>
                      {e.title}
                    </Box>
                  ))}
                </Box>
              ))}
            </Box>
            <Stack direction="row" spacing={2} sx={{ mt: 2, color: 'text.secondary', alignItems: 'center', flexWrap: 'wrap' }}>
              <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center' }}><Box sx={{ width: 12, height: 12, borderRadius: 1, bgcolor: 'primary.main' }} /><Typography variant="caption">Asmeninis</Typography></Stack>
              <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center' }}><Box sx={{ width: 12, height: 12, borderRadius: 1, bgcolor: 'secondary.light' }} /><Typography variant="caption">Grupės</Typography></Stack>
              <Typography variant="caption" sx={{ ml: 'auto', display: { xs: 'none', md: 'block' } }}>
                Spustelėkite dieną, kad sukurtumėte · ← → keiskite mėnesį
              </Typography>
            </Stack>
          </Paper>

          <Box>
            <Typography variant="h4" sx={{ mb: 1.5 }}>Šio mėnesio atsiskaitymai</Typography>
            {data.entries.length === 0 ? <EmptyState>Atsiskaitymų nėra.</EmptyState> : (
              <Stack spacing={1}>
                {data.entries.map((e) => (
                  <Paper key={e.id} variant="outlined" data-testid="entry" sx={{ p: 1.5, display: 'flex', alignItems: 'center', gap: 2 }}>
                    <Box sx={{ textAlign: 'center', minWidth: 56, py: 0.5, borderRadius: 2, bgcolor: 'action.hover' }}>
                      <Typography variant="h4" component="div">{e.due.substring(8, 10)}</Typography>
                      <Typography variant="caption" color="text.secondary">{e.due.substring(11)}</Typography>
                    </Box>
                    <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                      <Link component={RouterLink} to={`/calendar/${e.id}`} sx={{ fontWeight: 600 }}>{e.title}</Link>
                      <Typography variant="body2" color="text.secondary">{e.subjectName} · {e.due}</Typography>
                    </Box>
                    {e.groupName && <Chip size="small" color="secondary" label={e.groupName} />}
                    <Chip size="small" variant="outlined" label={e.statusLabel} data-testid="entry-status" />
                  </Paper>
                ))}
              </Stack>
            )}
          </Box>
        </Stack>

        <Card>
          <CardContent>
            <Typography variant="h5" sx={{ mb: 2 }}>Naujas atsiskaitymas</Typography>
            <Stack component="form" onSubmit={create} spacing={2}>
              <TextField name="title" label="Pavadinimas" slotProps={{ htmlInput: tid('as-title', { maxLength: 200 }) }} />
              <SelectField name="subjectId" label="Dalykas" testId="as-subject" defaultValue="">
                <option value="">— pasirinkite —</option>
                {data.subjects.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </SelectField>
              <TextField name="dueAt" type="datetime-local" label="Data ir laikas" slotProps={{ htmlInput: tid('as-due') }} />
              <RadioGroup name="scope" defaultValue="PERSONAL" row>
                <FormControlLabel value="PERSONAL" label="Asmeninis" control={<Radio slotProps={{ input: tid('as-personal') }} />} />
                <FormControlLabel value="GROUP" label="Grupės" control={<Radio slotProps={{ input: tid('as-group') }} />} />
              </RadioGroup>
              <SelectField name="groupId" label="Grupė (grupės atsiskaitymui)" testId="as-group-id" defaultValue=""
                           helperText={data.groups.length === 0 ? 'Prisijunkite prie grupės skiltyje „Grupės“.' : undefined}>
                <option value="">—</option>
                {data.groups.map((g) => <option key={g.id} value={g.id}>{g.name}</option>)}
              </SelectField>
              <Button type="submit" variant="contained" data-testid="as-submit">Išsaugoti</Button>
            </Stack>
          </CardContent>
        </Card>
      </Box>

      {createAt && (
        <QuickCreatePopover anchor={createAt.anchor} date={createAt.date} subjects={data.subjects} groups={data.groups}
                            onClose={() => setCreateAt(null)} onCreated={afterChange} />
      )}
      {entryAt && (
        <EntryPopover anchor={entryAt.anchor} entry={entryAt.entry} onClose={() => setEntryAt(null)} onChanged={afterChange} />
      )}
    </>
  );
}
