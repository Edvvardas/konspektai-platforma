import { useState, type FormEvent } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import { Box, Button, Stack, TextField, ToggleButton, ToggleButtonGroup, Popover, Typography } from '@mui/material';
import OpenInNewRounded from '@mui/icons-material/OpenInNewRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import { api } from '../../api';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { AssessmentDetail, CalendarEntry, CatalogItem } from '../../types';
import SelectField from '../../components/SelectField';

/** Iškart (be navigacijos) kuriamas atsiskaitymas: dienos langelio arba „Naujas“ mygtuko pop-over. */
export interface QuickCreateProps {
  anchor: HTMLElement;
  date: string;
  subjects: CatalogItem[];
  groups: CatalogItem[];
  onClose: () => void;
  onCreated: () => void;
}

const POPOVER_PAPER = { sx: { p: 2, width: 'min(320px, calc(100vw - 32px))' } };

export function QuickCreatePopover({ anchor, date, subjects, groups, onClose, onCreated }: QuickCreateProps) {
  const flash = useFlash();
  const [scope, setScope] = useState<'PERSONAL' | 'GROUP'>('PERSONAL');
  const [groupId, setGroupId] = useState('');
  const [title, setTitle] = useState('');
  const [subjectId, setSubjectId] = useState('');
  const [time, setTime] = useState('09:00');
  const [busy, setBusy] = useState(false);

  const groupMissing = scope === 'GROUP' && !groupId;
  const canSave = !busy && title.trim() !== '' && subjectId !== '' && !groupMissing && time !== '';

  const save = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!canSave) return;
    setBusy(true);
    try {
      const body: Record<string, unknown> = { title: title.trim(), subjectId, dueAt: `${date}T${time}`, scope };
      if (scope === 'GROUP') body.groupId = groupId;
      const result = await api<{ id: string; message: string }>('/api/calendar', { body });
      flash.success(result.message, `/calendar/${result.id}`);
      onCreated();
    } catch (err) {
      flash.error(errorMessage(err));
      setBusy(false);
    }
  };

  return (
    <Popover open anchorEl={anchor} onClose={onClose}
             anchorOrigin={{ vertical: 'bottom', horizontal: 'left' }}
             transformOrigin={{ vertical: 'top', horizontal: 'left' }}
             slotProps={{ paper: POPOVER_PAPER }}>
      <Stack component="form" onSubmit={save} spacing={1.5} data-testid="qc-form">
        <Typography variant="subtitle2" color="text.secondary">Naujas atsiskaitymas · {date}</Typography>
        <TextField name="title" label="Pavadinimas" size="small" autoFocus value={title}
                   onChange={(e) => setTitle(e.target.value)}
                   slotProps={{ htmlInput: tid('qc-title', { maxLength: 200 }) }} />
        <Stack direction="row" spacing={1}>
          <TextField name="time" type="time" label="Laikas" size="small" value={time}
                     onChange={(e) => setTime(e.target.value)} sx={{ width: 120 }}
                     slotProps={{ htmlInput: tid('qc-time'), inputLabel: { shrink: true } }} />
          <SelectField name="subjectId" label="Dalykas" size="small" testId="qc-subject" value={subjectId}
                       onChange={(e) => setSubjectId(e.target.value)} sx={{ flexGrow: 1, minWidth: 0 }}>
            <option value="">—</option>
            {subjects.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </SelectField>
        </Stack>
        <ToggleButtonGroup exclusive size="small" fullWidth value={scope}
                           onChange={(_, v) => { if (v) setScope(v); }} aria-label="Taikymas">
          <ToggleButton value="PERSONAL" data-testid="qc-personal">Asmeninis</ToggleButton>
          <ToggleButton value="GROUP" data-testid="qc-group" disabled={groups.length === 0}>Grupės</ToggleButton>
        </ToggleButtonGroup>
        {scope === 'GROUP' && groups.length > 0 && (
          <SelectField name="groupId" label="Grupė" size="small" testId="qc-group-id" value={groupId}
                       onChange={(e) => setGroupId(e.target.value)}>
            <option value="">—</option>
            {groups.map((g) => <option key={g.id} value={g.id}>{g.name}</option>)}
          </SelectField>
        )}
        <Button type="submit" variant="contained" disabled={!canSave} data-testid="qc-save">Išsaugoti</Button>
      </Stack>
    </Popover>
  );
}

/** Įvykio peržiūra: pagrindinė informacija, „Atidaryti“ ir (jei leidžiama) „Pašalinti“. */
export interface EntryPopoverProps {
  anchor: HTMLElement;
  entry: CalendarEntry;
  onClose: () => void;
  onChanged: () => void;
}

export function EntryPopover({ anchor, entry, onClose, onChanged }: EntryPopoverProps) {
  const flash = useFlash();
  const confirm = useConfirm();
  const { data: detail, reload } = useApi<AssessmentDetail>(`/api/calendar/${entry.id}`);
  const canDelete = !!detail && detail.canEdit && !detail.cancelled;

  const remove = async () => {
    if (!(await confirm('Ar tikrai pašalinti atsiskaitymą?', { confirmLabel: 'Pašalinti' }))) return;
    try {
      const result = await api<{ message: string }>(`/api/calendar/${entry.id}`, { method: 'DELETE' });
      flash.success(result.message);
      onChanged();
    } catch (err) {
      flash.error(errorMessage(err));
      reload();
    }
  };

  return (
    <Popover open anchorEl={anchor} onClose={onClose}
             anchorOrigin={{ vertical: 'bottom', horizontal: 'left' }}
             transformOrigin={{ vertical: 'top', horizontal: 'left' }}
             slotProps={{ paper: POPOVER_PAPER }}>
      <Stack spacing={1} data-testid="entry-popover">
        <Typography variant="h6" sx={{ fontWeight: 700, wordBreak: 'break-word', textDecoration: entry.cancelled ? 'line-through' : 'none' }}>
          {entry.title}
        </Typography>
        <Typography variant="body2" color="text.secondary">{entry.due}</Typography>
        <Typography variant="body2" color="text.secondary">
          {entry.subjectName}{entry.groupName ? ` · Grupė: ${entry.groupName}` : ' · Asmeninis'}
        </Typography>
        <Typography variant="body2" data-testid="entry-popover-status">{detail?.statusLabel ?? entry.statusLabel}</Typography>
        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', pt: 0.5 }}>
          <Button component={RouterLink} to={`/calendar/${entry.id}`} size="small" variant="outlined"
                  startIcon={<OpenInNewRounded />} data-testid="entry-open">Atidaryti</Button>
          {canDelete && (
            <Button size="small" color="error" startIcon={<DeleteOutlineRounded />} onClick={remove}
                    data-testid="entry-delete">Pašalinti</Button>
          )}
        </Box>
      </Stack>
    </Popover>
  );
}
