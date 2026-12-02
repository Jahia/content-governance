import React from 'react';

// @jahia/moonstone reads `document` when it loads, and unit tests run in Node with no DOM. The
// components the drawer tests render are plain elements here, which pass on the handlers that the tests
// in jsdom fire; any other is undefined.
const h = React.createElement;

export const Button = ({label, icon, isDisabled, onClick, size, variant, ...rest}) => h('button', {type: 'button', disabled: isDisabled, onClick, 'data-size': size, 'data-variant': variant, ...rest}, icon, label);
export const Typography = ({children, id, title, className}) => h('span', {id, title, className}, children);
export const Tab = ({children, ...rest}) => h('div', rest, children);
export const TabItem = ({label, icon, isSelected, isDisabled, size, onClick, ...rest}) => h('button', {type: 'button', disabled: isDisabled, ...rest}, icon, label);
export const Tooltip = ({children}) => children;
export const Loader = () => h('span', null, 'loading');
export const Close = () => null;
export const Chip = ({label}) => h('span', null, label);
export const Input = ({value, onChange, ...rest}) => h('input', {value, onChange, ...rest});
export const Textarea = ({value, onChange, ...rest}) => h('textarea', {value, onChange, ...rest});
export const Paper = ({children, ...rest}) => h('div', rest, children);
export const LayoutContent = ({header, content}) => h('div', null, header, content);
export const Header = ({title, mainActions}) => h('header', null, h('h1', null, title), mainActions);
// A switch calls back with (event, value, checked), as Moonstone's does
export const Switch = ({checked, isDisabled, onChange, ...rest}) => h('input', {
    type: 'checkbox', checked, disabled: isDisabled, onChange: e => onChange(e, e.target.value, e.target.checked), ...rest
});
// A dropdown is a select of the options of its groups, and calls back with (event, item), as Moonstone's does
export const Dropdown = ({data, value, label, isDisabled, onChange, placeholder, variant, size, hasSearch, ...rest}) => h('select', {
    value, disabled: isDisabled, 'data-has-search': hasSearch, onChange: e => onChange(e, {value: e.target.value}), ...rest
}, h('option', {value: ''}, label), ...data.flatMap(group => group.options.map(option => h('option', {
    key: option.value, value: option.value, disabled: option.isDisabled
}, option.label))));
// Moonstone draws the title of a banner in bold, above its text
export const Banner = ({title, children, className}) => h('div', {role: 'status', className}, title && h('strong', null, title), children);
// Icons draw an empty svg here, with the props they get, such as an aria-label
const icon = ({size, color, ...rest}) => h('svg', rest);
export const Reload = icon;
export const Download = icon;
export const Visibility = icon;
export const ChevronDown = icon;
export const ChevronUp = icon;
export const Check = icon;
export const Edit = icon;
export const Information = icon;
export const Warning = icon;
export const Report = icon;
export const HelpOutline = icon;
export const Copy = icon;
export const HandleDrag = icon;
