import { useState } from 'react';
import { Button, Chip, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow } from '@mui/material';
import GroupsRounded from '@mui/icons-material/GroupsRounded';
import PersonAddAltRounded from '@mui/icons-material/PersonAddAltRounded';
import ExitToAppRounded from '@mui/icons-material/ExitToAppRounded';
import { api } from '../api';
import { PageLoader } from '../auth';
import { useFlash } from '../flash';
import { errorMessage, useApi } from '../useApi';
import type { GroupRow } from '../types';
import EmptyState from '../components/EmptyState';
import PageHeader from '../components/PageHeader';

export default function Groups() {
  const { data, reload } = useApi<GroupRow[]>('/api/groups');
  const flash = useFlash();
  // Narystė, pakeista dar nepasibaigus užklausai (optimistinis atvaizdavimas), ir užklausos laukiančios eilutės.
  const [optimistic, setOptimistic] = useState<Record<string, boolean>>({});
  const [pending, setPending] = useState<Record<string, boolean>>({});
  if (!data) return <PageLoader />;

  const act = async (group: GroupRow, action: 'join' | 'leave') => {
    const nextMember = action === 'join';
    setOptimistic((o) => ({ ...o, [group.id]: nextMember }));
    setPending((p) => ({ ...p, [group.id]: true }));
    try {
      flash.success((await api<{ message: string }>(`/api/groups/${group.id}/${action}`, { method: 'POST' })).message);
    } catch (e) {
      flash.error(errorMessage(e));
    } finally {
      await reload().catch(() => {});
      setOptimistic((o) => { const { [group.id]: _drop, ...rest } = o; return rest; });
      setPending((p) => { const { [group.id]: _drop, ...rest } = p; return rest; });
    }
  };

  return (
    <>
      <PageHeader title="Studijų grupės" icon={<GroupsRounded />}
                  subtitle="Prisijunkite prie savo grupės – matysite bendrus grupės atsiskaitymus kalendoriuje." />
      {data.length === 0 ? <EmptyState>Grupių dar nėra.</EmptyState> : (
        <TableContainer component={Paper} variant="outlined">
          <Table>
            <TableHead>
              <TableRow><TableCell>Grupė</TableCell><TableCell>Studijų programa</TableCell><TableCell align="right" /></TableRow>
            </TableHead>
            <TableBody>
              {data.map((g) => {
                const member = optimistic[g.id] ?? g.member;
                const busy = !!pending[g.id];
                return (
                  <TableRow key={g.id} data-group={g.name} data-group-id={g.id} hover>
                    <TableCell sx={{ fontWeight: 600 }}>
                      {g.name} {member && <Chip size="small" color="success" variant="outlined" label="Narys" sx={{ ml: 1 }} />}
                    </TableCell>
                    <TableCell>{g.programName}</TableCell>
                    <TableCell align="right">
                      {member
                        ? <Button color="inherit" disabled={busy} startIcon={<ExitToAppRounded />}
                                  onClick={() => act(g, 'leave')} data-testid="group-leave">Išeiti</Button>
                        : <Button variant="contained" disabled={busy} startIcon={<PersonAddAltRounded />}
                                  onClick={() => act(g, 'join')} data-testid="group-join">Prisijungti</Button>}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </>
  );
}
